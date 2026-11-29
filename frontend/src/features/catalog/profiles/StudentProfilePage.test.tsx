import { afterEach, describe, expect, it, vi } from 'vitest'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes } from 'react-router'
import StudentProfilePage from './StudentProfilePage'

const auth = vi.hoisted(() => ({ role: 'TEACHER' }))

vi.mock('@/app/AuthProvider', () => ({
  useAuth: () => ({ me: { id: 'me-1', role: auth.role } }),
}))

const enrollment = {
  id: 'enr-1',
  teacherId: 'teacher-1',
  sessionsTotal: 12,
  sessionMinutes: 45,
  sessionsConsumed: 0,
  sessionsReserved: 0,
  sessionsRemaining: 12,
  status: 'ACTIVE',
}

async function openEnrollmentsTab() {
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
    const body = String(input).includes('/enrollments') ? [enrollment] : []
    return new Response(JSON.stringify(body), {
      status: 200,
      headers: { 'Content-Type': 'application/json' },
    })
  })
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/students/stu-1']}>
        <Routes>
          <Route path="/students/:id" element={<StudentProfilePage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
  await userEvent.click(await screen.findByRole('button', { name: /Gói học & Ghi danh \(1\)/ }))
}

describe('StudentProfilePage: link trang ghi danh', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('giáo vụ thấy link', async () => {
    auth.role = 'ADMIN'
    await openEnrollmentsTab()
    expect(screen.getByRole('link', { name: /Chi tiết & Học phí/ })).toHaveAttribute(
      'href',
      '/admin/enrollments/enr-1',
    )
  })

  it('giáo viên không thấy link', async () => {
    auth.role = 'TEACHER'
    await openEnrollmentsTab()
    expect(screen.getByText('Gói 12 buổi (45p)')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Chi tiết & Học phí/ })).not.toBeInTheDocument()
  })
})

describe('StudentProfilePage: đổi giáo viên theo học viên (FR-S32)', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('giáo vụ thấy nút "Đổi giáo viên" trên trang học viên và mở hộp thoại', async () => {
    auth.role = 'ADMIN'
    await openEnrollmentsTab()
    await userEvent.click(screen.getByRole('button', { name: 'Đổi giáo viên' }))
    expect(screen.getByRole('dialog', { name: 'Đổi giáo viên phụ trách' })).toBeInTheDocument()
  })

  it('giáo viên không thấy nút đổi giáo viên', async () => {
    auth.role = 'TEACHER'
    await openEnrollmentsTab()
    expect(screen.queryByRole('button', { name: 'Đổi giáo viên' })).not.toBeInTheDocument()
  })
})

describe('StudentProfilePage: giao bài kiểm tra (002 FR-S25)', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('giáo viên mở tab "Bài kiểm tra" thấy danh sách lần giao và nút giao bài', async () => {
    auth.role = 'TEACHER'
    await openEnrollmentsTab()
    await userEvent.click(screen.getByRole('button', { name: 'Bài kiểm tra' }))
    expect(await screen.findByRole('button', { name: 'Giao bài kiểm tra' })).toBeInTheDocument()
    expect(
      await screen.findByText('Chưa giao bài kiểm tra nào cho học viên này.'),
    ).toBeInTheDocument()
    const calls = vi.mocked(globalThis.fetch).mock.calls.map(([input]) => String(input))
    expect(calls.some((u) => u.includes('/test-assignments?studentId=stu-1'))).toBe(true)
  })
})

describe('StudentProfilePage: yêu cầu tư vấn (S-US1.9, review U7 F3)', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  function renderWith(consultations: unknown[]) {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input)
      const body = url.includes('/consultation-requests')
        ? consultations
        : url.includes('/users/admin-1')
          ? { id: 'admin-1', fullName: 'Giáo vụ Lan' }
          : []
      return new Response(JSON.stringify(body), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      })
    })
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/students/stu-1']}>
          <Routes>
            <Route path="/students/:id" element={<StudentProfilePage />} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    )
  }

  it('giáo vụ thấy yêu cầu tư vấn của học viên: trạng thái, SĐT, người xử lý', async () => {
    auth.role = 'ADMIN'
    renderWith([
      {
        id: 'c-1',
        studentId: 'stu-1',
        phone: '0901 234 567',
        preferredTime: 'Tối',
        note: 'Muốn học IELTS',
        status: 'CONTACTED',
        handledBy: 'admin-1',
        handledAt: '2026-11-22T08:00:00Z',
        handlerNote: '[22/11/2026 15:00] Đã gọi',
        createdAt: '2026-11-21T02:00:00Z',
      },
    ])
    const list = await screen.findByRole('list', { name: 'Yêu cầu tư vấn của học viên' })
    expect(within(list).getByText('Đã liên hệ')).toBeInTheDocument()
    expect(within(list).getByText('0901 234 567')).toBeInTheDocument()
    expect(within(list).getByText('[22/11/2026 15:00] Đã gọi')).toBeInTheDocument()
    expect(await within(list).findByText(/Giáo vụ Lan/)).toBeInTheDocument()
    const calls = vi.mocked(globalThis.fetch).mock.calls.map(([input]) => String(input))
    expect(calls.some((u) => u.includes('/consultation-requests?studentId=stu-1'))).toBe(true)
  })

  it('giáo viên không thấy khối yêu cầu tư vấn', async () => {
    auth.role = 'TEACHER'
    renderWith([])
    await screen.findByRole('button', { name: /Gói học & Ghi danh/ })
    expect(screen.queryByText('Yêu cầu tư vấn')).not.toBeInTheDocument()
    const calls = vi.mocked(globalThis.fetch).mock.calls.map(([input]) => String(input))
    expect(calls.some((u) => u.includes('/consultation-requests'))).toBe(false)
  })
})
