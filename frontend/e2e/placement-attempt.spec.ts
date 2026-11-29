import { expect, test, type Page } from '@playwright/test'
import {
  apiCall,
  apiToken,
  createActiveStudent,
  expectNoHorizontalScroll,
  login,
  RUN,
} from './helpers'

/**
 * Smoke test làm test thử trình độ với backend thật (T147; NFR-REL-03, NFR-UX-04, FR-S20, FR-S30,
 * FR-S31). Cần backend profile `local,demo-seed` (có bài test đầu vào công khai 20 câu, 30 phút),
 * Postgres, Mailpit và frontend dev với `VITE_USE_MOCKS=false`. Mỗi lần chạy tạo một học viên mới.
 */
const STUDENT_EMAIL = `hv.placement.${RUN}@demo.local`
const OFFLINE_MS = 30_000

/** Nhóm lựa chọn của câu thứ `n` (tên lấy từ tiêu đề "Câu n. …"). */
const question = (page: Page, n: number) =>
  page.getByRole('radiogroup', { name: new RegExp(`^Câu ${n}\\.`) })

/** Số giây còn lại trên đồng hồ "mm:ss". */
async function remainingSeconds(page: Page): Promise<number> {
  const text = (await page.getByRole('timer').innerText()).trim()
  const [m, s] = text.split(':').map(Number)
  return m * 60 + s
}

async function savedAnswers(token: string, attemptId: string) {
  const view = await apiCall(token, `/attempts/${attemptId}`)
  expect(view.status).toBe(200)
  return view.body.answers as { questionId: string; selectedOptionIds: string[] | null }[]
}

test('làm bài: mất mạng 30 giây không mất câu, đồng hồ không chạy lại; kết quả có chẩn đoán, không lộ đáp án', async ({
  browser,
}) => {
  test.setTimeout(240_000)
  const adminToken = await apiToken('admin@demo.local')
  await createActiveStudent(adminToken, STUDENT_EMAIL, `Học Viên Thử ${RUN}`)
  const studentToken = await apiToken(STUDENT_EMAIL)

  const page = await login(browser, STUDENT_EMAIL)
  const context = page.context()
  await page.goto('/student/placement')
  await page.getByRole('button', { name: 'Bắt đầu làm bài' }).click()
  await page.waitForURL(/\/student\/attempts\/[0-9a-f-]{36}$/)
  const attemptId = page.url().split('/').pop()!
  await expect(page.getByRole('timer')).toBeVisible()
  const questionIds: string[] = (
    await apiCall(studentToken, `/attempts/${attemptId}`)
  ).body.paper.groups.flatMap((g: { questions: { id: string }[] }) => g.questions.map((q) => q.id))

  // Hai câu đầu khi đang có mạng
  for (const n of [1, 2]) await question(page, n).getByRole('radio').first().check()
  await expect(page.getByRole('status')).toHaveText('Đã lưu')

  // Đánh dấu 2 từ chưa hiểu ở câu 11 ('rapid') và câu 12 ('generous')
  await page.getByRole('button', { name: 'Đánh dấu từ chưa hiểu' }).click()
  await question(page, 11).getByRole('button', { name: 'rapid', exact: true }).click()
  await question(page, 12).getByRole('button', { name: 'generous', exact: true }).click()
  await expect(
    question(page, 11).getByRole('button', { name: 'rapid', exact: true }),
  ).toHaveAttribute('aria-pressed', 'true')
  await expect(async () => {
    const view = await apiCall(studentToken, `/attempts/${attemptId}`)
    expect(view.body.unknownWords?.[questionIds[10]]).toEqual(['rapid'])
    expect(view.body.unknownWords?.[questionIds[11]]).toEqual(['generous'])
  }).toPass({ timeout: 10_000 })
  await page.getByRole('button', { name: 'Đánh dấu từ chưa hiểu' }).click()

  // Mất mạng ~30 giây, trả lời 3 câu: câu chưa lên server, hàng đợi giữ lại
  const beforeOffline = await remainingSeconds(page)
  await context.setOffline(true)
  for (const n of [3, 4, 5]) await question(page, n).getByRole('radio').nth(1).check()
  await expect(page.getByRole('status')).toHaveText('Chưa lưu, đang thử lại', { timeout: 10_000 })
  await page.waitForTimeout(OFFLINE_MS)
  expect(await savedAnswers(studentToken, attemptId)).toHaveLength(2)

  // Có mạng lại: hàng đợi tự gửi (backoff tối đa 10 giây)
  await context.setOffline(false)
  await expect(async () => {
    const saved = await savedAnswers(studentToken, attemptId)
    expect(saved.map((a) => a.questionId).sort()).toEqual(questionIds.slice(0, 5).sort())
  }).toPass({ timeout: 30_000 })

  // Tải lại: 3 câu vẫn được chọn, đồng hồ theo giờ server (không quay về 30:00)
  await page.reload()
  for (const n of [3, 4, 5]) {
    await expect(question(page, n).getByRole('radio').nth(1)).toBeChecked()
  }
  const afterReload = await remainingSeconds(page)
  expect(afterReload).toBeLessThan(beforeOffline - OFFLINE_MS / 1000 + 5)
  expect(afterReload).toBeGreaterThan(0)

  // Trang làm bài ở màn hình hẹp
  await page.setViewportSize({ width: 360, height: 740 })
  await expectNoHorizontalScroll(page)
  await page.setViewportSize({ width: 1280, height: 900 })

  // Nộp bài
  await page.getByRole('button', { name: 'Nộp bài' }).click()
  await page.getByRole('button', { name: 'Xác nhận nộp' }).click()
  await page.waitForURL(new RegExp(`/student/attempts/${attemptId}/result$`))

  await expect(page.getByText('Kết quả test thử trình độ')).toBeVisible()
  const skills = page.getByRole('table', { name: 'Kết quả theo kỹ năng' })
  await expect(skills.getByRole('rowheader')).toHaveCount(5)
  const diagnosis = page.getByRole('region', { name: 'Chẩn đoán' })
  await expect(diagnosis).toBeVisible()
  await expect(
    diagnosis.getByRole('list', { name: 'Theo loại kiến thức' }).getByRole('listitem'),
  ).toHaveCount(3)
  await expect(
    diagnosis
      .getByRole('list', { name: 'Chủ đề yếu' })
      .or(diagnosis.getByText('Chưa thấy chủ đề yếu rõ rệt', { exact: false })),
  ).toBeVisible()
  await expect(diagnosis.getByText('Mức từ vựng ước lượng', { exact: true })).toBeVisible()
  const marked = diagnosis.getByRole('group', { name: 'Từ đã đánh dấu' })
  await expect(marked.getByText('rapid', { exact: true })).toBeVisible()
  await expect(marked.getByText('generous', { exact: true })).toBeVisible()

  // Không lộ đáp án (FR-S20): không có dòng đáp án đúng, API không có khóa đáp án
  await expect(page.getByText('Đáp án đúng', { exact: false })).toHaveCount(0)
  await expect(page.getByText('Giải thích:', { exact: false })).toHaveCount(0)
  const result = await apiCall(studentToken, `/attempts/${attemptId}`)
  expect(result.body.source).toBe('PLACEMENT')
  for (const answer of result.body.answers) {
    expect(answer).not.toHaveProperty('correctOptionIds')
    expect(answer).not.toHaveProperty('explanation')
  }

  // Trang kết quả ở màn hình 360×740 không cuộn ngang
  await page.setViewportSize({ width: 360, height: 740 })
  await page.reload()
  await expect(page.getByRole('region', { name: 'Chẩn đoán' })).toBeVisible()
  await expectNoHorizontalScroll(page)

  await context.close()
})
