import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setupServer } from 'msw/node'
import { http, HttpResponse } from 'msw'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router'
import {
  PAYMENT_INSTRUCTIONS,
  prospectHandlers,
  resetProspectMock,
} from '@/mocks/handlers/prospect'
import OfferingsPage from './OfferingsPage'

// Gói mở bán và tự đăng ký (S-US4.3, S-US4.4) trên MSW prospect.ts.
const server = setupServer(...prospectHandlers)

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' })
  HTMLDialogElement.prototype.showModal = function () {
    this.setAttribute('open', '')
  }
  HTMLDialogElement.prototype.close = function () {
    this.removeAttribute('open')
  }
})
beforeEach(() => resetProspectMock())
afterEach(() => {
  cleanup()
  server.resetHandlers()
})
afterAll(() => server.close())

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <OfferingsPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const vnd = (n: number) => n.toLocaleString('vi-VN') + ' đ'

describe('OfferingsPage (S-US4.4)', () => {
  it('liệt kê gói mở bán: khóa, số buổi, thời lượng, thời hạn, giá VND', async () => {
    renderPage()
    const list = await screen.findByRole('list', { name: 'Gói học mở đăng ký' })
    const items = within(list).getAllByRole('listitem')
    expect(items).toHaveLength(2)
    const ielts = items[0]
    expect(within(ielts).getByText('IELTS')).toBeInTheDocument()
    expect(within(ielts).getByText('IELTS 24 buổi × 60 phút, 90 ngày')).toBeInTheDocument()
    expect(within(ielts).getByText('24 buổi')).toBeInTheDocument()
    expect(within(ielts).getByText('60 phút')).toBeInTheDocument()
    expect(within(ielts).getByText('90 ngày')).toBeInTheDocument()
    expect(within(ielts).getByText(vnd(7_200_000))).toBeInTheDocument()
  })

  it('xác nhận rồi tạo ghi danh chờ thanh toán và hiện hướng dẫn thanh toán', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(
      await screen.findByRole('button', { name: 'Đăng ký Giao tiếp 12 buổi × 45 phút, 90 ngày' }),
    )
    const dialog = screen.getByRole('dialog')
    expect(within(dialog).getByText(vnd(3_000_000))).toBeInTheDocument()
    await user.click(within(dialog).getByRole('button', { name: 'Xác nhận đăng ký' }))

    expect(await screen.findByRole('heading', { name: 'Đã đăng ký gói học' })).toBeInTheDocument()
    expect(screen.getByText(/đang chờ/)).toBeInTheDocument()
    expect(await screen.findByText(PAYMENT_INSTRUCTIONS)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'trang Gói học' })).toHaveAttribute(
      'href',
      '/student/packages',
    )
  })

  it('hủy hộp xác nhận thì không tạo ghi danh', async () => {
    const user = userEvent.setup()
    let created = 0
    server.use(
      http.post('*/api/v1/me/enrollments', () => {
        created++
        return HttpResponse.json({}, { status: 201 })
      }),
    )
    renderPage()
    await user.click(
      await screen.findByRole('button', { name: 'Đăng ký IELTS 24 buổi × 60 phút, 90 ngày' }),
    )
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Hủy bỏ' }))
    expect(created).toBe(0)
    expect(screen.queryByRole('heading', { name: 'Đã đăng ký gói học' })).not.toBeInTheDocument()
  })

  it('409 SELF_ENROLLMENT_PENDING_EXISTS → gợi ý liên hệ giáo vụ', async () => {
    const user = userEvent.setup()
    renderPage()
    const register = async (name: string) => {
      await user.click(await screen.findByRole('button', { name: `Đăng ký ${name}` }))
      await user.click(
        within(screen.getByRole('dialog')).getByRole('button', { name: 'Xác nhận đăng ký' }),
      )
    }
    await register('IELTS 24 buổi × 60 phút, 90 ngày')
    await screen.findByRole('heading', { name: 'Đã đăng ký gói học' })
    cleanup()

    renderPage()
    await register('Giao tiếp 12 buổi × 45 phút, 90 ngày')
    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('đang chờ thanh toán')
    expect(alert).toHaveTextContent('liên hệ giáo vụ')
    expect(within(alert).getByRole('link', { name: 'Gửi yêu cầu tư vấn' })).toBeInTheDocument()
  })

  it('không có gói mở bán → trạng thái trống', async () => {
    server.use(http.get('*/api/v1/offerings', () => HttpResponse.json([])))
    renderPage()
    expect(await screen.findByText('Chưa có gói nào mở đăng ký')).toBeInTheDocument()
  })

  it('chọn kỳ hạn nhiều tháng cập nhật số buổi, giá giảm và gửi months khi tự đăng ký', async () => {
    let postedBody: unknown = null
    server.use(
      http.get('*/api/v1/offerings', () =>
        HttpResponse.json([
          {
            packageId: 'pkg-multi',
            courseName: 'IELTS',
            packageName: 'IELTS 10 buổi',
            sessions: 10,
            sessionMinutes: 60,
            validityDays: 30,
            priceVnd: 1_000_000,
            discountTiers: [
              {
                months: 3,
                discountPercent: 10,
                sessions: 30,
                validityDays: 90,
                listPriceVnd: 3_000_000,
                finalPriceVnd: 2_700_000,
              },
            ],
          },
        ]),
      ),
      http.post('*/api/v1/me/enrollments', async ({ request }) => {
        postedBody = await request.json()
        return HttpResponse.json(
          {
            id: 'enr-multi',
            studentId: 'user-student-1',
            teacherId: null,
            packageId: 'pkg-multi',
            sessionsTotal: 30,
            sessionsReserved: 0,
            sessionsConsumed: 0,
            sessionsRemaining: 30,
            sessionMinutes: 60,
            priceVnd: 2_700_000,
            activatedAt: null,
            expiresAt: null,
            status: 'PENDING_PAYMENT',
            source: 'SELF',
            durationMonths: 3,
            version: 0,
          },
          { status: 201 },
        )
      }),
    )

    const user = userEvent.setup()
    renderPage()
    const tierBtn = await screen.findByRole('button', { name: '3 tháng (-10%)' })
    await user.click(tierBtn)

    expect(screen.getByText('30 buổi')).toBeInTheDocument()
    expect(screen.getByText('90 ngày')).toBeInTheDocument()
    expect(screen.getByText(vnd(3_000_000))).toBeInTheDocument()
    expect(screen.getByText(vnd(2_700_000))).toBeInTheDocument()
    expect(screen.getByText('-10%')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Đăng ký IELTS 10 buổi' }))
    const dialog = screen.getByRole('dialog')
    expect(within(dialog).getByText(vnd(2_700_000))).toBeInTheDocument()
    await user.click(within(dialog).getByRole('button', { name: 'Xác nhận đăng ký' }))

    expect(await screen.findByRole('heading', { name: 'Đã đăng ký gói học' })).toBeInTheDocument()
    expect(postedBody).toEqual({ packageId: 'pkg-multi', months: 3 })
  })
})
