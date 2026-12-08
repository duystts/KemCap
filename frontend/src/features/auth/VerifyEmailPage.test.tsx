import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { MemoryRouter, Route, Routes } from 'react-router'
import VerifyEmailPage from './VerifyEmailPage'

const server = setupServer(
  http.post('*/api/v1/auth/verify-email', async ({ request }) => {
    const { token } = (await request.json()) as { token: string }
    if (token === 'adult') return HttpResponse.json({ status: 'ACTIVE' })
    if (token === 'child') return HttpResponse.json({ status: 'AWAITING_GUARDIAN_CONSENT' })
    return HttpResponse.json(
      { status: 410, code: 'TOKEN_INVALID', detail: 'Liên kết không hợp lệ' },
      { status: 410 },
    )
  }),
)

beforeAll(() => server.listen())
afterEach(() => server.resetHandlers())
afterAll(() => server.close())

function renderAt(url: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path="/verify-email" element={<VerifyEmailPage />} />
          <Route path="/guardian-pending" element={<p>Trang chờ người giám hộ</p>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('VerifyEmailPage (002 FR-S02, FR-S04)', () => {
  it('ACTIVE: báo thành công và có nút đăng nhập', async () => {
    renderAt('/verify-email?token=adult')
    expect(await screen.findByText(/Email đã được xác thực/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Đăng nhập' })).toHaveAttribute('href', '/login')
  })

  it('AWAITING_GUARDIAN_CONSENT: chuyển tới /guardian-pending', async () => {
    renderAt('/verify-email?token=child')
    expect(await screen.findByText('Trang chờ người giám hộ')).toBeInTheDocument()
  })

  it('410: báo link hết hiệu lực và chỉ tới trang gửi lại', async () => {
    renderAt('/verify-email?token=expired')
    expect(
      await screen.findByText(/Link xác thực đã hết hạn hoặc đã được dùng/),
    ).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Gửi lại email xác thực' })).toHaveAttribute(
      'href',
      '/resend-verification',
    )
  })

  it('không có token: báo link không hợp lệ', async () => {
    renderAt('/verify-email')
    expect(
      await screen.findByText(/Link xác thực đã hết hạn hoặc đã được dùng/),
    ).toBeInTheDocument()
  })
})
