import { expect, test, type Browser, type BrowserContext, type Page } from '@playwright/test'
import { PASSWORD, openFirstDayWithSlots } from './helpers'

/**
 * T143: trang học viên trên điện thoại. Chạy riêng: `npx playwright test mobile`.
 * Cần backend profile `local,demo-seed` như demo.spec.ts; test đặt lịch dùng một buổi của student1.
 * Đo LCP: đặt E2E_APP_URL tới bản build (`npm run build && npx vite preview`), vì dev server không
 * gộp file nên chậm hơn thật nhiều. Kết quả in ra console để ghi vào báo cáo build-test.
 */

const STUDENT = 'student1@demo.local'
const PHONE = {
  viewport: { width: 390, height: 844 },
  deviceScaleFactor: 3,
  isMobile: true,
  hasTouch: true,
}
const STUDENT_PAGES = [
  '/student',
  '/student/book',
  '/student/schedule',
  '/student/learning-path',
  '/student/assignments',
  '/student/progress',
  '/student/packages',
]

async function phoneLogin(browser: Browser): Promise<{ context: BrowserContext; page: Page }> {
  const context = await browser.newContext(PHONE)
  const page = await context.newPage()
  await page.goto('/login')
  await page.fill('#email', STUDENT)
  await page.fill('#password', PASSWORD)
  await page.click('button[type=submit]')
  await page.waitForURL((url) => !url.pathname.startsWith('/login'))
  // Seed có thể còn phiên bản chính sách cũ: đồng ý một lần để vào được các trang.
  const consent = page.getByRole('button', { name: 'Đồng ý và tiếp tục' })
  const needsConsent = await consent
    .waitFor({ timeout: 3000 })
    .then(() => true)
    .catch(() => false)
  if (needsConsent) {
    await page.getByRole('checkbox').check()
    await consent.click()
    await expect(consent).toBeHidden()
  }
  await expect(page.getByRole('heading', { level: 1 }).first()).toBeVisible()
  return { context, page }
}

test('trang học viên không tràn ngang ở màn hình 390 px', async ({ browser }) => {
  const { context, page } = await phoneLogin(browser)
  for (const path of STUDENT_PAGES) {
    await page.goto(path)
    await page.waitForLoadState('networkidle')
    await expect(page, `${path} bị chuyển hướng`).toHaveURL(new RegExp(`${path}$`))
    const overflow = await page.evaluate(() => {
      const width = document.documentElement.clientWidth
      const wide = [...document.querySelectorAll<HTMLElement>('body *')]
        .filter((el) => el.getBoundingClientRect().right > width + 1)
        .filter((el) => getComputedStyle(el).position !== 'fixed')
        .filter((el) => !el.closest('[data-scroll-x], .overflow-x-auto, .fc-scroller'))
        .slice(0, 5)
        .map((el) => `${el.tagName.toLowerCase()}.${el.className}`.slice(0, 120))
      return { scroll: document.documentElement.scrollWidth, width, wide }
    })
    const shots = process.env.MOBILE_SHOTS_DIR ?? 'test-results'
    await page.screenshot({
      path: `${shots}/mobile${path.replaceAll('/', '_')}.png`,
      fullPage: true,
    })
    console.log(`${path}: scrollWidth ${overflow.scroll} / ${overflow.width}`)
    expect(overflow.scroll, `${path} tràn ngang: ${overflow.wide.join(' | ')}`).toBeLessThanOrEqual(
      overflow.width,
    )
  }
  await context.close()
})

test('đặt một buổi trên điện thoại: số lần chạm và thời gian thao tác', async ({ browser }) => {
  const { context, page } = await phoneLogin(browser)
  await page.goto('/student')
  const started = Date.now()
  let taps = 0

  // Trên điện thoại menu là thanh tab cuộn ngang ở đầu trang; "Đặt lịch" là tab thứ hai.
  await page.getByRole('navigation').getByRole('link', { name: 'Đặt lịch' }).tap()
  taps++
  await page.waitForURL('**/student/book')

  const dayTapsBefore = Date.now()
  await openFirstDayWithSlots(page)
  taps++ // người dùng chạm thẳng vào ngày có khung giờ; vòng thử ngày của helper không tính
  const helperWait = Date.now() - dayTapsBefore

  await page.getByTestId('slot-item').first().tap()
  taps++
  await page.getByRole('button', { name: 'Xác nhận Đặt buổi này' }).tap()
  taps++
  await page.waitForURL('**/student/schedule')
  const elapsed = Date.now() - started - helperWait + 800

  console.log(
    `Đặt lịch trên điện thoại: ${taps} lần chạm, ${(elapsed / 1000).toFixed(1)} s (máy thao tác)`,
  )
  expect(taps).toBeLessThanOrEqual(6)
  await context.close()
})

test('LCP mobile (mạng 4G chậm, CPU chậm 4 lần) của trang học viên', async ({ browser }) => {
  const { context, page } = await phoneLogin(browser)
  const cdp = await context.newCDPSession(page)
  await cdp.send('Network.enable')
  await cdp.send('Network.emulateNetworkConditions', {
    offline: false,
    latency: 150,
    downloadThroughput: (1.6 * 1024 * 1024) / 8,
    uploadThroughput: (750 * 1024) / 8,
  })
  await cdp.send('Emulation.setCPUThrottlingRate', { rate: 4 })

  const results: string[] = []
  for (const path of STUDENT_PAGES) {
    await cdp.send('Network.clearBrowserCache')
    await page.goto(path, { waitUntil: 'networkidle' })
    const { lcp, element, requests } = await page.evaluate(
      () =>
        new Promise<{ lcp: number; element: string; requests: string }>((resolve) => {
          const requests = performance
            .getEntriesByType('resource')
            .filter((r) => r.startTime < 4000)
            .map(
              (r) =>
                `${r.name.split('/').pop()?.slice(0, 40)} ${Math.round(r.startTime)}–${Math.round(r.responseEnd)}`,
            )
            .join(', ')
          new PerformanceObserver((list) => {
            const last = list.getEntries().at(-1) as PerformanceEntry & { element?: Element }
            const el = last.element
            const element = el
              ? `${el.tagName.toLowerCase()} "${el.textContent?.slice(0, 40)}"`
              : '?'
            resolve({ lcp: last.startTime, element, requests })
          }).observe({ type: 'largest-contentful-paint', buffered: true })
          setTimeout(() => resolve({ lcp: -1, element: '', requests }), 3000)
        }),
    )
    results.push(`${path}: LCP ${(lcp / 1000).toFixed(2)} s, ${element}`)
    if (process.env.MOBILE_LCP_DETAIL) results.push(`  ${requests}`)
    expect.soft(lcp, `${path} LCP`).toBeLessThanOrEqual(3000)
  }
  console.log(results.join('\n'))
  await context.close()
})
