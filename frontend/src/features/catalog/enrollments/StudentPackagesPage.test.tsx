import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router'
import StudentPackagesPage from './StudentPackagesPage'

vi.mock('@/app/AuthProvider', () => ({
  useAuth: () => ({ me: { id: 'stu-1', role: 'STUDENT' } }),
}))

const days = (n: number) => new Date(Date.now() + n * 24 * 3600 * 1000).toISOString()
const vnd = (n: number) => n.toLocaleString('vi-VN') + ' đ'

const base = {
  id: 'e-1',
  studentId: 'stu-1',
  teacherId: 't-1',
  packageId: 'p-1',
  sessionsTotal: 12,
  sessionsReserved: 1,
  sessionsConsumed: 3,
  sessionsRemaining: 8,
  sessionMinutes: 45,
  activatedAt: days(-10),
  expiresAt: days(60),
  status: 'ACTIVE',
  version: 0,
}

const statement = {
  enrollmentId: 'e-1',
  amountDueVnd: 3000000,
  amountPaidVnd: 1000000,
  debtVnd: 2000000,
  payments: [
    {
      id: 'p-1',
      amountVnd: 1000000,
      paidAt: '2026-11-02',
      method: 'BANK_TRANSFER',
      adjustment: false,
      recordedBy: 'a',
      recordedAt: '2026-11-02T10:00:00Z',
    },
    {
      id: 'p-2',
      amountVnd: -50000,
      paidAt: '2026-11-03',
      method: 'OTHER',
      adjustment: true,
      recordedBy: 'a',
      recordedAt: '2026-11-03T10:00:00Z',
    },
  ],
}

function json(status: number, body: unknown) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function renderPage(enrollments: unknown[], payments: () => Response = () => json(200, statement)) {
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) =>
    String(input).endsWith('/payments') ? payments() : json(200, enrollments),
  )
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <StudentPackagesPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeAll(() => {
  HTMLDialogElement.prototype.showModal = function () {
    this.setAttribute('open', '')
  }
  HTMLDialogElement.prototype.close = function () {
    this.removeAttribute('open')
  }
})

describe('StudentPackagesPage', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('hiện công nợ và lịch sử thanh toán chỉ đọc, kể cả điều chỉnh', async () => {
    renderPage([base])

    expect(await screen.findByText(vnd(2000000))).toBeInTheDocument()
    const table = screen.getByRole('table', { name: 'Lịch sử thanh toán' })
    expect(within(table).getByText('02/11/2026')).toBeInTheDocument()
    expect(within(table).getByText('Chuyển khoản')).toBeInTheDocument()
    expect(within(table).getByText('Điều chỉnh')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /thu|Ghi nhận/i })).not.toBeInTheDocument()
  })

  it('không có banner khi còn nhiều buổi và còn hạn', async () => {
    renderPage([base])

    await screen.findByText(vnd(2000000))
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it.each([
    [2, 60, /còn 2 buổi/],
    [8, 5, /còn 5 ngày sử dụng/],
  ])('banner gia hạn: còn %i buổi, %i ngày', async (remaining, day, text) => {
    renderPage([{ ...base, sessionsRemaining: remaining, expiresAt: days(day) }])

    expect(await screen.findByRole('status')).toHaveTextContent(text)
  })

  it('đúng ngưỡng: 3 buổi và 8 ngày thì chưa nhắc', async () => {
    renderPage([{ ...base, sessionsRemaining: 3, expiresAt: days(8) }])

    await screen.findByText(vnd(2000000))
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('gói đã hết hạn không hiện banner gia hạn', async () => {
    renderPage([{ ...base, status: 'EXPIRED', sessionsRemaining: 1, expiresAt: days(-2) }])

    await screen.findByText(vnd(2000000))
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('chờ thanh toán: có giải thích, không có nút đặt lịch', async () => {
    renderPage([{ ...base, status: 'PENDING_PAYMENT', expiresAt: null, activatedAt: null }])

    expect(
      await screen.findByText(/sau khi giáo vụ ghi nhận thanh toán đầu tiên/),
    ).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Đặt lịch ngay' })).not.toBeInTheDocument()
  })

  it('chờ thanh toán do giáo vụ tạo: không có nút hủy', async () => {
    renderPage([
      { ...base, status: 'PENDING_PAYMENT', source: 'ADMIN', expiresAt: null, activatedAt: null },
    ])

    await screen.findByText(/sau khi giáo vụ ghi nhận thanh toán đầu tiên/)
    expect(screen.queryByRole('button', { name: 'Hủy đăng ký' })).not.toBeInTheDocument()
  })

  it('tự đăng ký chờ thanh toán (review U7 F4): hướng dẫn thanh toán và hủy có xác nhận', async () => {
    const pending = {
      ...base,
      status: 'PENDING_PAYMENT',
      source: 'SELF',
      sessionsReserved: 0,
      sessionsConsumed: 0,
      expiresAt: null,
      activatedAt: null,
    }
    let cancelled = 0
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input)
      if (url.endsWith('/payments')) return json(200, statement)
      if (url.endsWith('/me/student-status')) {
        return json(200, {
          prospect: false,
          pendingSelfEnrollmentId: cancelled ? null : 'e-1',
          pendingPackageName: cancelled ? null : 'Giao tiếp 12 buổi',
        })
      }
      if (url.endsWith('/offerings/payment-instructions')) {
        return json(200, { text: 'Chuyển khoản tới tài khoản 0123' })
      }
      if (url.endsWith('/me/enrollments/e-1/cancel')) {
        cancelled++
        return json(200, { ...pending, status: 'CANCELLED' })
      }
      return json(200, [cancelled ? { ...pending, status: 'CANCELLED' } : pending])
    })
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <StudentPackagesPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )
    const user = userEvent.setup()

    expect(await screen.findByText('Chuyển khoản tới tài khoản 0123')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Hủy đăng ký' }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByText(/Giao tiếp 12 buổi/)).toBeInTheDocument()
    await user.click(within(dialog).getByRole('button', { name: 'Hủy đăng ký' }))

    await waitFor(() => expect(cancelled).toBe(1))
    await waitFor(() =>
      expect(screen.queryByRole('button', { name: 'Hủy đăng ký' })).not.toBeInTheDocument(),
    )
  })

  it('lỗi tải học phí không làm mất thông tin gói', async () => {
    renderPage([base], () => json(500, { code: 'INTERNAL_ERROR', message: 'x' }))

    expect(await screen.findByText('Không tải được thông tin học phí.')).toBeInTheDocument()
    expect(screen.getByText('12 buổi (45 phút/buổi)')).toBeInTheDocument()
  })
})
