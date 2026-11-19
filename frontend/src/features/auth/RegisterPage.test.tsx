import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import RegisterPage from './RegisterPage'

let lastBody: Record<string, unknown> | null = null

const server = setupServer(
  http.get('*/api/v1/auth/policy', () => HttpResponse.json({ currentPolicyVersion: '2026-11' })),
  http.post('*/api/v1/auth/register', async ({ request }) => {
    lastBody = (await request.json()) as Record<string, unknown>
    return new HttpResponse(null, { status: 202 })
  }),
)

beforeAll(() => server.listen())
afterEach(() => {
  server.resetHandlers()
  lastBody = null
})
afterAll(() => server.close())

function SentProbe() {
  const location = useLocation()
  return <p>Trang đã gửi: {(location.state as { email?: string } | null)?.email}</p>
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/register']}>
        <Routes>
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/register/sent" element={<SentProbe />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

async function fillValid(user: ReturnType<typeof userEvent.setup>) {
  await user.type(screen.getByLabelText('Họ và tên'), 'Nguyễn Văn An')
  await user.type(screen.getByLabelText('Email'), 'an@test.local')
  await user.type(screen.getByLabelText('Ngày sinh'), '2000-05-06')
  await user.type(screen.getByLabelText('Mật khẩu'), 'Matkhau123')
  await user.click(screen.getByRole('checkbox'))
}

describe('RegisterPage (002 FR-S01, NFR-UX-02)', () => {
  it('báo lỗi tại từng ô khi để trống, mật khẩu yếu hoặc chưa đồng ý', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.type(screen.getByLabelText('Email'), 'khong-hop-le')
    await user.type(screen.getByLabelText('Mật khẩu'), 'chicochu')
    await user.click(screen.getByRole('button', { name: 'Đăng ký' }))

    expect(await screen.findByText('Nhập họ và tên')).toBeInTheDocument()
    expect(screen.getByText('Email không hợp lệ')).toBeInTheDocument()
    expect(screen.getByText('Nhập ngày sinh')).toBeInTheDocument()
    expect(screen.getByText('Mật khẩu tối thiểu 8 ký tự, có chữ và số')).toBeInTheDocument()
    expect(screen.getByText('Bạn cần đồng ý điều khoản và chính sách dữ liệu')).toBeInTheDocument()
    expect(lastBody).toBeNull()
  })

  it('ngày sinh ở tương lai bị từ chối', async () => {
    const user = userEvent.setup()
    renderPage()
    const next = new Date(Date.now() + 3 * 24 * 3600 * 1000).toISOString().slice(0, 10)
    await user.type(screen.getByLabelText('Ngày sinh'), next)
    await user.click(screen.getByRole('button', { name: 'Đăng ký' }))
    expect(await screen.findByText('Ngày sinh phải trước hôm nay')).toBeInTheDocument()
  })

  it('ô đồng ý có link tới /policy', () => {
    renderPage()
    expect(screen.getByRole('link', { name: /chính sách dữ liệu/ })).toHaveAttribute(
      'href',
      '/policy',
    )
  })

  it('gửi thành công thì chuyển sang /register/sent kèm phiên bản chính sách và múi giờ', async () => {
    const user = userEvent.setup()
    renderPage()
    await fillValid(user)
    await user.click(screen.getByRole('button', { name: 'Đăng ký' }))

    expect(await screen.findByText('Trang đã gửi: an@test.local')).toBeInTheDocument()
    expect(lastBody).toMatchObject({
      fullName: 'Nguyễn Văn An',
      email: 'an@test.local',
      dateOfBirth: '2000-05-06',
      acceptedPolicyVersion: '2026-11',
    })
    expect(typeof lastBody?.timezone).toBe('string')
    expect(lastBody).not.toHaveProperty('phone')
  })

  it('429 RATE_LIMITED hiện thông điệp tiếng Việt', async () => {
    server.use(
      http.post('*/api/v1/auth/register', () =>
        HttpResponse.json(
          { status: 429, code: 'RATE_LIMITED', retryAfterSeconds: 600 },
          { status: 429 },
        ),
      ),
    )
    const user = userEvent.setup()
    renderPage()
    await fillValid(user)
    await user.click(screen.getByRole('button', { name: 'Đăng ký' }))

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('Bạn thao tác quá nhiều lần')
    expect(alert).toHaveTextContent('10 phút')
    expect(screen.getByRole('button', { name: 'Đăng ký' })).toBeEnabled()
  })
})
