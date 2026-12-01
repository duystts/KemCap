import { afterAll, afterEach, beforeAll, describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { RequireRole } from './RequireRole'

const auth = vi.hoisted(() => ({
  role: 'STUDENT' as 'STUDENT' | 'ADMIN',
  status: 'authenticated' as 'authenticated' | 'anonymous',
}))

vi.mock('./AuthProvider', () => ({
  useAuth: () => ({
    status: auth.status,
    me:
      auth.status === 'authenticated'
        ? { id: 'u-1', role: auth.role, consentRequired: false }
        : null,
  }),
}))

let prospect = true

function LoginProbe() {
  const location = useLocation()
  return <p>Đăng nhập {location.pathname + location.search}</p>
}

const server = setupServer(
  http.get('*/api/v1/me/student-status', () =>
    HttpResponse.json({ prospect, pendingSelfEnrollmentId: null }),
  ),
)

beforeAll(() => server.listen())
afterEach(() => {
  server.resetHandlers()
  prospect = true
  auth.role = 'STUDENT'
  auth.status = 'authenticated'
})
afterAll(() => server.close())

function renderAt(url: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route element={<RequireRole roles={['STUDENT']} />}>
            <Route path="/student" element={<p>Trang chủ học viên</p>} />
            <Route path="/student/book" element={<p>Trang đặt lịch</p>} />
            <Route path="/student/welcome" element={<p>Trang chào</p>} />
            <Route path="/student/placement" element={<p>Trang test thử</p>} />
            <Route path="/student/attempts/:id" element={<p>Trang làm bài</p>} />
          </Route>
          <Route path="/admin" element={<p>Trang giáo vụ</p>} />
          <Route path="/login" element={<LoginProbe />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('RequireRole — học viên tiềm năng (002 FR-S05)', () => {
  it.each(['/student', '/student/book'])('prospect mở %s thì về /student/welcome', async (url) => {
    renderAt(url)
    expect(await screen.findByText('Trang chào')).toBeInTheDocument()
  })

  it.each([
    ['/student/placement', 'Trang test thử'],
    ['/student/attempts/a-1', 'Trang làm bài'],
  ])('prospect vẫn mở được %s', async (url, text) => {
    renderAt(url)
    expect(await screen.findByText(text)).toBeInTheDocument()
  })

  it('học viên đã có ghi danh kích hoạt giữ hành vi cũ', async () => {
    prospect = false
    renderAt('/student/book')
    expect(await screen.findByText('Trang đặt lịch')).toBeInTheDocument()
  })

  it('không đọc được trạng thái thì giữ hành vi cũ', async () => {
    server.use(
      http.get('*/api/v1/me/student-status', () =>
        HttpResponse.json({ status: 500, code: 'INTERNAL_ERROR' }, { status: 500 }),
      ),
    )
    renderAt('/student')
    expect(await screen.findByText('Trang chủ học viên')).toBeInTheDocument()
  })

  it('vai trò khác vẫn bị chuyển về trang chủ của vai trò', async () => {
    auth.role = 'ADMIN'
    renderAt('/student')
    expect(await screen.findByText('Trang giáo vụ')).toBeInTheDocument()
  })
})

describe('RequireRole — chưa đăng nhập (PUB-004)', () => {
  it('chuyển về /login kèm ?redirect= là trang đang mở', async () => {
    auth.status = 'anonymous'
    renderAt('/student/book')
    expect(
      await screen.findByText('Đăng nhập /login?redirect=%2Fstudent%2Fbook'),
    ).toBeInTheDocument()
  })
})
