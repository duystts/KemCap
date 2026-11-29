import { expect, test, type Page } from '@playwright/test'
import {
  birthDateYearsAgo,
  expectNoHorizontalScroll,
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

    await context.close()
  })
}
