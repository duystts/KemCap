import { afterAll, afterEach, beforeAll, describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { MemoryRouter, Route, Routes } from 'react-router'
import { authApi } from '@/lib/api/auth'
import LoginPage from './LoginPage'

vi.mock('@/app/AuthProvider', () => ({
  useAuth: () => ({
    status: 'anonymous',
    me: null,
    login: async (email: string, password: string) => {
      await authApi.login(email, password)
      return { role: 'STUDENT' }
    },
  }),
}))

let resent: string | null = null

const server = setupServer(
  http.post('*/api/v1/auth/login', async ({ request }) => {
    const { email } = (await request.json()) as { email: string }
    const code = email.startsWith('pending')
      ? 'EMAIL_NOT_VERIFIED'
      : email.startsWith('child')
        ? 'GUARDIAN_CONSENT_PENDING'
        : email.startsWith('deactivated')
          ? 'ACCOUNT_DEACTIVATED'
          : null
    if (code) return HttpResponse.json({ status: 403, code }, { status: 403 })
    return HttpResponse.json({ status: 401, code: 'UNAUTHENTICATED' }, { status: 401 })
  }),
  http.post('*/api/v1/auth/resend-verification', async ({ request }) => {
    resent = ((await request.json()) as { email: string }).email
    return new HttpResponse(null, { status: 202 })
  }),
)

beforeAll(() => server.listen())
afterEach(() => {
  server.resetHandlers()
  resent = null
})
afterAll(() => server.close())

function renderPage(url = '/login') {
  return render(
    <MemoryRouter initialEntries={[url]}>
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/student" element={<p>Trang chủ học viên</p>} />
        <Route path="/sessions/:id/classroom" element={<p>Phòng học</p>} />
        <Route path="/guardian-pending" element={<p>Trang chờ người giám hộ</p>} />
      </Routes>
    </MemoryRouter>,
  )
}

async function submit(email: string) {
  const user = userEvent.setup()
  await user.type(screen.getByLabelText('Email'), email)
  await user.type(screen.getByLabelText('Mật khẩu'), 'Matkhau123')
  await user.click(screen.getByRole('button', { name: 'Đăng nhập' }))
  return user
}

describe('LoginPage — tài khoản tự đăng ký chưa hoạt động (002 FR-S04)', () => {
  it('có link Đăng ký cạnh Quên mật khẩu', () => {
    renderPage()
    expect(screen.getByRole('link', { name: 'Đăng ký' })).toHaveAttribute('href', '/register')
    expect(screen.getByRole('link', { name: 'Quên mật khẩu?' })).toBeInTheDocument()
  })

  it('403 EMAIL_NOT_VERIFIED: hiện nút gửi lại email xác thực', async () => {
    renderPage()
    const user = await submit('pending@test.local')

    const resend = await screen.findByRole('button', { name: 'Gửi lại email xác thực' })
    await user.click(resend)
    expect(await screen.findByText(/Đã gửi lại email xác thực/)).toBeInTheDocument()
    expect(resent).toBe('pending@test.local')
  })

  it('403 GUARDIAN_CONSENT_PENDING: chuyển tới /guardian-pending', async () => {
    renderPage()
    await submit('child@test.local')
    expect(await screen.findByText('Trang chờ người giám hộ')).toBeInTheDocument()
  })

  it('403 ACCOUNT_DEACTIVATED: báo rõ tài khoản bị ngừng, không nhầm với sai mật khẩu (CRS-001)', async () => {
    renderPage()
    await submit('deactivated@test.local')
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Tài khoản của bạn đã bị ngừng kích hoạt. Vui lòng liên hệ giáo vụ để được hỗ trợ.',
    )
    expect(screen.queryByRole('button', { name: 'Gửi lại email xác thực' })).toBeNull()
  })

  it('sai mật khẩu vẫn là lỗi chung, không có nút gửi lại', async () => {
    renderPage()
    await submit('other@test.local')
    expect(await screen.findByRole('alert')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Gửi lại email xác thực' })).toBeNull()
  })
})

describe('LoginPage — quay lại trang đang mở sau khi đăng nhập (PUB-004)', () => {
  const okLogin = () =>
    server.use(
      http.post('*/api/v1/auth/login', () =>
        HttpResponse.json({ accessToken: 't', expiresIn: 900 }),
      ),
    )

  it('?redirect= nội bộ: đăng nhập xong về đúng phòng học', async () => {
    okLogin()
    renderPage('/login?redirect=%2Fsessions%2Fses-1%2Fclassroom')
    await submit('hv@test.local')
    expect(await screen.findByText('Phòng học')).toBeInTheDocument()
  })

  it('?redirect= trỏ ra trang ngoài: bỏ qua, về trang chủ theo vai trò', async () => {
    okLogin()
    renderPage('/login?redirect=%2F%2Fevil.example')
    await submit('hv@test.local')
    expect(await screen.findByText('Trang chủ học viên')).toBeInTheDocument()
  })
})
