import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest'
import { cleanup, render, screen, waitFor, within } from '@testing-library/react'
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
import { SelfEnrollmentCard } from './SelfEnrollmentCard'

// Thẻ ghi danh tự đăng ký đang chờ thanh toán (S-US4.5, S-US4.7) trên MSW prospect.ts.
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

function renderCard() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <div data-testid="host">
          <SelfEnrollmentCard />
        </div>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

async function selfEnroll(packageId: string) {
  const res = await fetch('http://localhost/api/v1/me/enrollments', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ packageId }),
  })
  expect(res.status).toBe(201)
}

describe('SelfEnrollmentCard (S-US4.7)', () => {
  it('không có ghi danh chờ → không hiện gì', async () => {
    renderCard()
    await new Promise((r) => setTimeout(r, 50))
    expect(screen.getByTestId('host')).toBeEmptyDOMElement()
  })

  it('có ghi danh chờ → thẻ "Chờ thanh toán", học phí, hướng dẫn thanh toán', async () => {
    await selfEnroll('pkg-talk-12')
    renderCard()
    expect(
      await screen.findByRole('heading', { name: 'Giao tiếp 12 buổi × 45 phút, 90 ngày' }),
    ).toBeInTheDocument()
    expect(screen.getByText('Chờ thanh toán')).toBeInTheDocument()
    expect(await screen.findByText((3_000_000).toLocaleString('vi-VN') + ' đ')).toBeInTheDocument()
    expect(await screen.findByText(PAYMENT_INSTRUCTIONS)).toBeInTheDocument()
  })

  it('hủy cần xác nhận; hủy xong thẻ biến mất', async () => {
    const user = userEvent.setup()
    await selfEnroll('pkg-ielts-24')
    renderCard()
    await user.click(await screen.findByRole('button', { name: 'Hủy đăng ký' }))
    const dialog = screen.getByRole('dialog')
    expect(within(dialog).getByText('Hủy đăng ký gói học?')).toBeInTheDocument()

    // giữ lại: thẻ vẫn còn
    await user.click(within(dialog).getByRole('button', { name: 'Giữ lại' }))
    expect(screen.getByRole('heading', { name: /IELTS 24 buổi/ })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Hủy đăng ký' }))
    await user.click(
      within(screen.getByRole('dialog')).getByRole('button', { name: 'Hủy đăng ký' }),
    )
    await waitFor(() => expect(screen.getByTestId('host')).toBeEmptyDOMElement())
  })

  it('tên gói lấy từ student-status, kể cả khi gói đã thôi mở bán (review U7 F11)', async () => {
    await selfEnroll('pkg-talk-12')
    server.use(http.get('*/api/v1/offerings', () => HttpResponse.json([])))
    renderCard()
    expect(
      await screen.findByRole('heading', { name: 'Giao tiếp 12 buổi × 45 phút, 90 ngày' }),
    ).toBeInTheDocument()
  })

  it('hủy lỗi (gói vừa được kích hoạt): báo liên hệ giáo vụ và làm mới thẻ (review U7 F6)', async () => {
    const user = userEvent.setup()
    await selfEnroll('pkg-ielts-24')
    renderCard()
    await user.click(await screen.findByRole('button', { name: 'Hủy đăng ký' }))
    // giáo vụ vừa ghi thanh toán: hết ghi danh chờ
    server.use(
      http.post('*/api/v1/me/enrollments/:id/cancel', () =>
        HttpResponse.json(
          { status: 409, code: 'ENROLLMENT_NOT_CANCELLABLE', detail: 'x' },
          { status: 409 },
        ),
      ),
      http.get('*/api/v1/me/student-status', () =>
        HttpResponse.json({ prospect: false, pendingSelfEnrollmentId: null }),
      ),
    )
    await user.click(
      within(screen.getByRole('dialog')).getByRole('button', { name: 'Hủy đăng ký' }),
    )
    await waitFor(() => expect(screen.getByTestId('host')).toBeEmptyDOMElement())
  })
})
