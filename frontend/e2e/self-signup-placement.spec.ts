import { expect, test, type Browser, type Page } from '@playwright/test'
import {
  apiCall,
  apiToken,
  birthDateYearsAgo,
  dialog,
  ensureConsent,
  expectNoHorizontalScroll,
  login,
  PASSWORD,
  RUN,
  verifyEmailLink,
} from './helpers'

/**
 * Smoke toàn luồng tự đăng ký (T208; US1, US3, US4): đăng ký → link xác thực từ Mailpit → xác thực →
 * đăng nhập học viên tiềm năng → trang chào → làm test đầu vào (seed demo) → nộp → kết quả có CEFR
 * theo kỹ năng → yêu cầu tư vấn → tự ghi danh gói mở bán → hướng dẫn thanh toán.
 *
 * Cần backend profile `local,demo-seed`, Postgres, Mailpit và frontend dev (`VITE_USE_MOCKS=false`).
 * Mỗi lần chạy tạo 2 email mới (2 lần đăng ký/IP; giới hạn 5 lần/IP/giờ, khởi động lại backend để
 * xóa bộ đếm nếu chạy lại nhiều lần).
 *
 * 003 (T046, chỉ chạy ở khung máy tính): chấm xong test đầu vào thì hệ thống tự lập bản nháp lộ
 * trình → giáo vụ nhận thông báo, mở tab Lộ trình → phân công giáo viên (seed `teacher1`) và thu học
 * phí cho gói tự ghi danh → giáo viên thấy nhãn "Có lộ trình chờ duyệt", duyệt bản nháp → học viên
 * thấy lộ trình có dòng "Lập từ kết quả test đầu vào ngày …" và thông báo lộ trình đã sẵn sàng.
 */
const VIEWPORTS = [
  { label: 'máy tính', width: 1280, height: 900 },
  { label: '360×740', width: 360, height: 740 },
]

async function checkNoHorizontalScroll(page: Page, narrow: boolean) {
  if (narrow) await expectNoHorizontalScroll(page)
}

for (const viewport of VIEWPORTS) {
  test(`tự đăng ký tới hướng dẫn thanh toán (${viewport.label})`, async ({ browser }) => {
    test.setTimeout(180_000)
    const narrow = viewport.width < 400
    const email = `hv.tudangky.${RUN}.${viewport.width}@demo.local`
    const context = await browser.newContext({
      viewport: { width: viewport.width, height: viewport.height },
    })
    const page = await context.newPage()

    // 1. Đăng ký
    await page.goto('/register')
    await page.fill('#fullName', `Tự Đăng Ký ${RUN}`)
    await page.fill('#email', email)
    await page.fill('#dateOfBirth', birthDateYearsAgo(20))
    await page.fill('#password', PASSWORD)
    await page.locator('input[type=checkbox]').check()
    await checkNoHorizontalScroll(page, narrow)
    await page.getByRole('button', { name: 'Đăng ký', exact: true }).click()
    await page.waitForURL(/\/register\/sent$/)

    // 2. Link xác thực trong Mailpit → xác thực
    const link = new URL(await verifyEmailLink(email))
    await page.goto(link.pathname + link.search)
    await expect(page.getByText('Xác thực thành công')).toBeVisible()

    // 3. Đăng nhập → trang chào của học viên tiềm năng
    await page.getByRole('link', { name: 'Đăng nhập' }).click()
    await page.fill('#email', email)
    await page.fill('#password', PASSWORD)
    await page.click('button[type=submit]')
    await page.waitForURL(/\/student\/welcome$/)
    await expect(page.getByRole('heading', { name: /Chào mừng/ })).toBeVisible()
    await checkNoHorizontalScroll(page, narrow)

    // 4. Làm test đầu vào (bài công khai của seed demo), trả lời 2 câu rồi nộp
    await page.getByRole('link', { name: /Làm test thử/ }).click()
    await page.getByRole('button', { name: 'Bắt đầu làm bài' }).click()
    await page.waitForURL(/\/student\/attempts\/[0-9a-f-]{36}$/)
    await expect(page.getByRole('timer')).toBeVisible()
    for (const n of [1, 2]) {
      await page
        .getByRole('radiogroup', { name: new RegExp(`^Câu ${n}\\.`) })
        .getByRole('radio')
        .first()
        .check()
    }
    await expect(page.getByRole('status')).toHaveText('Đã lưu')
    await checkNoHorizontalScroll(page, narrow)
    await page.getByRole('button', { name: 'Nộp bài' }).click()
    await page.getByRole('button', { name: 'Xác nhận nộp' }).click()
    await page.waitForURL(/\/student\/attempts\/[0-9a-f-]{36}\/result$/)

    // 5. Kết quả: CEFR theo từng kỹ năng có câu (bỏ trống tự luận nên Viết chấm ngay, không chờ chấm)
    await expect(page.getByText('Kết quả test thử trình độ')).toBeVisible()
    const skills = page.getByRole('table', { name: 'Kết quả theo kỹ năng' })
    await expect(skills.getByRole('rowheader')).toHaveCount(5)
    for (const skill of ['Nghe', 'Đọc', 'Ngữ pháp và từ vựng', 'Viết']) {
      await expect(
        skills.getByRole('row', { name: new RegExp(`^${skill} .*(Dưới A1|A1|A2|B1|B2|C1|C2)$`) }),
      ).toBeVisible()
    }
    await checkNoHorizontalScroll(page, narrow)

    // 6. Yêu cầu tư vấn
    await page.goto('/student/consultation')
    await page.fill('#consult-phone', '0901 234 567')
    await page.getByRole('button', { name: 'Gửi yêu cầu tư vấn' }).click()
    await expect(page.getByRole('heading', { name: 'Yêu cầu đang mở' })).toBeVisible()
    await checkNoHorizontalScroll(page, narrow)

    // 7. Tự ghi danh một gói mở bán → hướng dẫn thanh toán
    await page.goto('/student/offerings')
    const offerings = page.getByRole('list', { name: 'Gói học mở đăng ký' })
    await offerings
      .getByRole('button', { name: /^Đăng ký / })
      .first()
      .click()
    await page.getByRole('button', { name: 'Xác nhận đăng ký' }).click()
    await expect(page.getByRole('heading', { name: 'Đã đăng ký gói học' })).toBeVisible()
    await expect(page.getByText('Hướng dẫn thanh toán')).toBeVisible()
    await expect(page.getByText(/Chuyển khoản/)).toBeVisible()
    await checkNoHorizontalScroll(page, narrow)

    // 8–11. Bản nháp lộ trình từ test đầu vào (003)
    if (!narrow) await draftPathFlow(browser, page, `Tự Đăng Ký ${RUN}`)

    await context.close()
  })
}

/** Mở chuông thông báo, chờ (thông báo gửi bất đồng bộ) rồi bấm thông báo có tiêu đề `title`. */
async function openNotification(page: Page, title: string, label: string) {
  const item = page.getByRole('button', { name: new RegExp(title) })
  await expect(async () => {
    await page.reload()
    await page.getByRole('button', { name: 'Thông báo', exact: true }).click()
    await expect(item.first()).toBeVisible({ timeout: 3_000 })
  }).toPass({ timeout: 30_000 })
  await expect(item.first()).toContainText(label)
  await item.first().click()
}

async function draftPathFlow(browser: Browser, studentPage: Page, studentName: string) {
  // 8. Giáo vụ nhận thông báo bản nháp → mở hồ sơ học viên ở tab Lộ trình
  // Database dev cũ có thể chưa đồng ý chính sách mới → đồng ý qua API để không vướng màn đồng ý
  await ensureConsent(await apiToken('admin@demo.local'))
  await ensureConsent(await apiToken('teacher1@demo.local'))
  const admin = await login(browser, 'admin@demo.local')
  await openNotification(admin, `Có bản nháp lộ trình cho ${studentName}`, 'Bản nháp lộ trình')
  await admin.waitForURL(/\/admin\/students\/[0-9a-f-]{36}\?tab=path$/)
  await expect(admin.getByText('Bản nháp — học viên chưa thấy')).toBeVisible()
  await expect(admin.getByRole('heading', { name: /^Bản nháp lộ trình:/ })).toBeVisible()

  // 9. Phân công giáo viên cho gói tự ghi danh rồi thu học phí → học viên hết là học viên tiềm năng
  await admin.getByRole('button', { name: /Gói học & Ghi danh/ }).click()
  await admin
    .getByRole('link', { name: /Chi tiết & Học phí/ })
    .first()
    .click()
  await admin.waitForURL(/\/admin\/enrollments\/[0-9a-f-]{36}$/)
  const enrollmentId = admin.url().split('/').pop()!
  await expect(async () => {
    await admin.getByRole('button', { name: 'Phân công giáo viên', exact: true }).click()
    await expect(admin.getByRole('heading', { name: 'Phân công giáo viên phụ trách' })).toBeVisible(
      {
        timeout: 3_000,
      },
    )
  }).toPass({ timeout: 20_000 })
  const teacherSelect = admin.locator('#change-teacher-select')
  const teacherOption = teacherSelect.locator('option', { hasText: 'Nguyễn Thị Lan' })
  await teacherSelect.selectOption((await teacherOption.getAttribute('value'))!)
  await dialog(admin).getByRole('button', { name: 'Xác nhận', exact: true }).click()
  await expect(admin.getByText('Chưa phân công')).toBeHidden()

  const adminToken = await apiToken('admin@demo.local')
  const statement = await apiCall(adminToken, `/enrollments/${enrollmentId}/payments`)
  expect(statement.status, 'bảng kê học phí').toBe(200)
  await admin.getByRole('button', { name: 'Thu học phí' }).first().click()
  const payment = dialog(admin)
  await payment.locator('input[type=number]').fill(String(statement.body.debtVnd))
  await payment.getByRole('button', { name: 'Xác nhận thu học phí' }).click()
  await expect(payment.getByRole('button', { name: 'Xác nhận thu học phí' })).toBeHidden()
  await expect(admin.getByText('Đang dùng').first()).toBeVisible()
  await admin.context().close()

  // 10. Giáo viên phụ trách thấy nhãn chờ duyệt → duyệt bản nháp (chưa có lộ trình nên không hỏi lý do)
  const teacher = await login(browser, 'teacher1@demo.local')
  await teacher.goto('/teacher/students')
  const row = teacher.locator('tbody tr', { hasText: studentName })
  await row.getByRole('link', { name: 'Có lộ trình chờ duyệt' }).click()
  await teacher.waitForURL(/\/teacher\/students\/[0-9a-f-]{36}\?tab=path$/)

  // trước khi duyệt học viên chưa thấy gì về bản nháp (FR-P10, verify R9)
  await studentPage.goto('/student/learning-path')
  await expect(studentPage.getByText('Chưa có lộ trình học tập cá nhân')).toBeVisible()
  await expect(studentPage.getByText(/bản nháp/i)).toHaveCount(0)

  // sửa bản nháp không cần lý do (FR-P12), lưu xong mới duyệt được
  const objective = teacher.getByRole('textbox', { name: /^Mục tiêu chủ đề 1\.1$/ })
  await objective.fill(`Giáo viên chỉnh ${RUN}`)
  await expect(teacher.getByText('Lưu thay đổi trước khi duyệt.')).toBeVisible()
  await teacher.getByRole('button', { name: 'Lưu bản nháp', exact: true }).click()
  await expect(teacher.getByText('Đã lưu bản nháp.')).toBeVisible()
  await expect(teacher.getByText('Lưu thay đổi trước khi duyệt.')).toBeHidden()

  await teacher.getByRole('button', { name: 'Duyệt', exact: true }).click()
  await expect(teacher.getByText(/^Đã duyệt\./).first()).toBeVisible()
  await expect(
    teacher.getByText(/Lập từ kết quả test đầu vào ngày \d{2}\/\d{2}\/\d{4}/).first(),
  ).toBeVisible()
  await teacher.context().close()

  // 11. Học viên nhận thông báo và thấy lộ trình có dòng nguồn
  await openNotification(studentPage, 'Lộ trình học của bạn đã sẵn sàng', 'Lộ trình học')
  await studentPage.waitForURL(/\/student\/learning-path$/)
  await expect(
    studentPage.getByText(/Lập từ kết quả test đầu vào ngày \d{2}\/\d{2}\/\d{4}/).first(),
  ).toBeVisible()
  // lộ trình học viên thấy là bản giáo viên đã sửa
  await expect(studentPage.getByText(`Giáo viên chỉnh ${RUN}`)).toBeVisible()
}
