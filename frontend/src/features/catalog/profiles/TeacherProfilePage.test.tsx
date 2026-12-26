import { afterEach, describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes } from 'react-router'
import TeacherProfilePage from './TeacherProfilePage'

const auth = vi.hoisted(() => ({ id: 'tea-1', role: 'TEACHER' }))

vi.mock('@/app/AuthProvider', () => ({
  useAuth: () => ({
    me: { id: auth.id, role: auth.role, fullName: 'Cô Lan', email: 'lan@test.local' },
  }),
}))
vi.mock('@/features/scheduling/AvailabilityEditor', () => ({ default: () => null }))

function json(status: number, body: unknown) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

type Call = { url: string; method: string; body?: unknown }

function renderPage(
  as: { id: string; role: string },
  path: string,
  meetingUrl: string | null,
  onPut?: (body: { meetingUrl: string | null }) => Response,
) {
  auth.id = as.id
  auth.role = as.role
  const calls: Call[] = []
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
    const url = String(input)
    const method = init?.method ?? 'GET'
    const body = init?.body ? JSON.parse(String(init.body)) : undefined
    calls.push({ url, method, body })
    if (url.endsWith('/meeting-url') && method === 'PUT') {
      return onPut
        ? onPut(body)
        : json(200, { userId: 'tea-1', specialties: [], meetingUrl: body.meetingUrl })
    }
    if (url.includes('/teachers/tea-1/profile')) {
      return json(200, { userId: 'tea-1', specialties: [], meetingUrl })
    }
    return json(200, { id: 'tea-1', fullName: 'Cô Lan', email: 'lan@test.local', status: 'ACTIVE' })
  })
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/teacher/profile" element={<TeacherProfilePage />} />
          <Route path="/admin/teachers/:id" element={<TeacherProfilePage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
  return calls
}

describe('TeacherProfilePage: link phòng học', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('giáo viên tự nhập link https và lưu', async () => {
    const calls = renderPage({ id: 'tea-1', role: 'TEACHER' }, '/teacher/profile', null)

    expect(await screen.findByText('Chưa cài link phòng học.')).toBeInTheDocument()
    await userEvent.type(
      screen.getByLabelText('Link phòng học'),
      'https://meet.google.com/abc-defg-hij',
    )
    await userEvent.click(screen.getByRole('button', { name: 'Lưu link' }))

    expect(
      calls.find((c) => c.method === 'PUT' && c.url.endsWith('/teachers/tea-1/meeting-url'))?.body,
    ).toEqual({ meetingUrl: 'https://meet.google.com/abc-defg-hij' })
  })

  it('link không phải https bị chặn ngay trên form', async () => {
    const calls = renderPage({ id: 'tea-1', role: 'TEACHER' }, '/teacher/profile', null)

    await userEvent.type(await screen.findByLabelText('Link phòng học'), 'http://meet.google.com/x')
    await userEvent.click(screen.getByRole('button', { name: 'Lưu link' }))

    expect(screen.getByText('Link phải bắt đầu bằng https://')).toBeInTheDocument()
    expect(calls.some((c) => c.method === 'PUT')).toBe(false)
  })

  it('giáo vụ sửa được và xóa link (gửi null)', async () => {
    const calls = renderPage(
      { id: 'adm-1', role: 'ADMIN' },
      '/admin/teachers/tea-1',
      'https://zoom.us/j/123',
    )

    const input = await screen.findByLabelText('Link phòng học')
    expect(input).toHaveValue('https://zoom.us/j/123')
    await userEvent.clear(input)
    await userEvent.click(screen.getByRole('button', { name: 'Lưu link' }))

    expect(calls.find((c) => c.method === 'PUT' && c.url.endsWith('/meeting-url'))?.body).toEqual({
      meetingUrl: null,
    })
  })

  it('mở và đóng modal cập nhật hồ sơ bằng nút Đóng có icon ×', async () => {
    renderPage({ id: 'tea-1', role: 'TEACHER' }, '/teacher/profile', null)

    await userEvent.click(await screen.findByRole('button', { name: 'Cập nhật thông tin' }))
    expect(screen.getByRole('heading', { name: 'Cập nhật hồ sơ giáo viên' })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Đóng' }))
    expect(
      screen.queryByRole('heading', { name: 'Cập nhật hồ sơ giáo viên' }),
    ).not.toBeInTheDocument()
  })
})
