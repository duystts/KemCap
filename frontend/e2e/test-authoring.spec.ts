import { expect, test } from '@playwright/test'
import { apiCall, apiToken, ensureConsent, login, RUN } from './helpers'

/**
 * Smoke test soạn bài với backend thật (T105, rút gọn): giáo vụ tạo bài Test đầu vào, thêm câu
 * một đáp án và câu tự luận, xuất bản khi thiếu nhãn chẩn đoán → thấy danh sách lỗi, gắn nhãn,
 * xuất bản lại → phiên bản 1. Không gồm tải mp3 và nhóm nghe/đọc (để T106/T242 thử tay).
 */
const TITLE = `Test đầu vào e2e ${RUN}`

test('giáo vụ soạn bài có nhãn: xuất bản lỗi → sửa → xuất bản phiên bản 1', async ({ browser }) => {
  test.setTimeout(120_000)
  const adminToken = await apiToken('admin@demo.local')
  await ensureConsent(adminToken)
  const page = await login(browser, 'admin@demo.local')

  await page.goto('/admin/tests')
  await page.getByRole('button', { name: 'Tạo bài' }).click()
  const form = page.getByRole('form', { name: 'Tạo bài kiểm tra' })
  await form.getByLabel('Tên bài').fill(TITLE)
  await form.getByLabel('Mục đích').selectOption('PLACEMENT')
  await form.getByRole('button', { name: 'Tạo và soạn' }).click()
  await page.waitForURL(/\/admin\/tests\/[0-9a-f-]{36}\/edit$/)
  const testId = page.url().split('/').at(-2)!

  await page.getByLabel('Thời gian làm bài (phút)').fill('15')
  const toolbar = page.getByRole('toolbar', { name: 'Thêm câu' })
  await toolbar.getByRole('button', { name: 'Một đáp án' }).click()
  await page.getByLabel('Nội dung câu 1', { exact: true }).fill('She ___ a teacher.')
  await page.getByRole('textbox', { name: 'Lựa chọn A của câu 1', exact: true }).fill('is')
  await page.getByRole('textbox', { name: 'Lựa chọn B của câu 1', exact: true }).fill('are')
  await page.getByLabel('Lựa chọn A là đáp án đúng', { exact: true }).check()
  await toolbar.getByRole('button', { name: 'Tự luận' }).click()
  await page.getByLabel('Nội dung câu 2', { exact: true }).fill('Write about your weekend.')
  await expect(page.getByRole('status', { name: 'Trạng thái lưu' })).toHaveText(/Đã lưu/, {
    timeout: 15_000,
  })

  // Thiếu nhãn chẩn đoán: bị chặn, có danh sách lỗi
  await page.getByRole('button', { name: 'Xuất bản' }).click()
  const issues = page.getByRole('region', { name: /Chưa xuất bản được: còn \d+ lỗi/ })
  await expect(issues).toBeVisible()
  await expect(issues.getByRole('listitem').first()).toBeVisible()

  // Gắn nhãn cho cả hai câu
  for (const [i, knowledge] of [
    [0, 'GRAMMAR'],
    [1, 'COMPREHENSION'],
  ] as const) {
    await page.getByLabel('Mức CEFR').nth(i).selectOption('A2')
    await page.getByLabel('Loại kiến thức').nth(i).selectOption(knowledge)
    await page.getByLabel('Chủ đề', { exact: true }).nth(i).selectOption({ index: 1 })
  }
  await expect(page.getByRole('status', { name: 'Trạng thái lưu' })).toHaveText(/Đã lưu/, {
    timeout: 15_000,
  })

  await page.getByRole('button', { name: 'Xuất bản' }).click()
  await expect(async () => {
    const detail = await apiCall(adminToken, `/tests/${testId}`)
    expect(detail.body.status).toBe('PUBLISHED')
    expect(detail.body.currentVersionNumber).toBe(1)
  }).toPass({ timeout: 15_000 })
  await page.goto('/admin/tests')
  const row = page.getByRole('row', { name: new RegExp(TITLE) })
  await expect(row).toContainText('Phiên bản 1')
  await page.context().close()
})
