import { afterEach, describe, expect, it, vi } from 'vitest'
import { render, screen, within } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router'
import TeacherHomePage from './TeacherHomePage'

vi.mock('@/app/AuthProvider', () => ({
  useAuth: () => ({
    me: {
      id: 'tea-1',
      role: 'TEACHER',
      fullName: 'Cô Lan',
      timezone: 'Asia/Ho_Chi_Minh',
    },
  }),
}))

function json(body: unknown) {
  return new Response(JSON.stringify(body), {
    status: 200,
    headers: { 'Content-Type': 'application/json' },
  })
}

function renderPage(sessions: unknown[]) {
  const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
    const url = String(input)
    if (url.includes('/sessions?status=BOOKED')) return json(sessions)
    if (url.includes('/students')) {
      return json([
        { id: 'stu-1', fullName: 'Học viên A' },
        { id: 'stu-2', fullName: 'Học viên B' },
      ])
    }
    if (url.includes('/session-reports')) return json([])
    return json([])
  })
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <TeacherHomePage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
  return fetchMock
}

describe('TeacherHomePage', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('gọi GET /sessions?status=BOOKED và hiện nút Vào lớp ngay cho buổi trong khung mở phòng', async () => {
    const now = Date.now()
    const openSession = {
      id: 's-open',
      enrollmentId: 'e-1',
      teacherId: 'tea-1',
      studentId: 'stu-1',
      startsAt: new Date(now + 5 * 60_000).toISOString(),
      endsAt: new Date(now + 50 * 60_000).toISOString(),
      status: 'BOOKED',
      version: 1,
    }
    const laterSession = {
      id: 's-later',
      enrollmentId: 'e-2',
      teacherId: 'tea-1',
      studentId: 'stu-2',
      startsAt: new Date(now + 3 * 3600_000).toISOString(),
      endsAt: new Date(now + 4 * 3600_000).toISOString(),
      status: 'BOOKED',
      version: 1,
    }

    const fetchMock = renderPage([laterSession, openSession])

    const items = await screen.findAllByRole('listitem')
    expect(within(items[0]).getByText('Học viên A')).toBeInTheDocument()
    expect(within(items[0]).getByRole('link', { name: 'Vào lớp ngay' })).toHaveAttribute(
      'href',
      '/sessions/s-open/classroom',
    )
    expect(within(items[1]).getByText('Học viên B')).toBeInTheDocument()
    expect(within(items[1]).getByText('Mở trước 10 phút')).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledWith(
      expect.stringContaining('/sessions?status=BOOKED'),
      expect.any(Object),
    )
    expect(fetchMock).toHaveBeenCalledWith(
      expect.stringContaining('/session-reports?status=PENDING'),
      expect.any(Object),
    )
  })

  it('hiện trạng thái trống khi không có lịch dạy sắp tới', async () => {
    renderPage([])
    expect(await screen.findByText(/Chưa có buổi dạy nào sắp tới/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Cập nhật lịch rảnh' })).toHaveAttribute(
      'href',
      '/teacher/availability',
    )
  })
})
