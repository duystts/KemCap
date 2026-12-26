import { useEffect } from 'react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router'
import ScheduleCalendar from './ScheduleCalendar'

const calendarMounts = vi.hoisted(() => ({ count: 0 }))

vi.mock('@fullcalendar/react', () => ({
  default: function MockFullCalendar({
    datesSet,
  }: {
    datesSet?: (arg: { start: Date; end: Date }) => void
  }) {
    useEffect(() => {
      calendarMounts.count += 1
      datesSet?.({
        start: new Date('2026-12-21T00:00:00.000Z'),
        end: new Date('2026-12-28T00:00:00.000Z'),
      })
    }, [datesSet])
    return (
      <div data-testid="mock-calendar">
        <button
          type="button"
          onClick={() =>
            datesSet?.({
              start: new Date('2026-12-28T00:00:00.000Z'),
              end: new Date('2027-01-04T00:00:00.000Z'),
            })
          }
        >
          Tuần sau
        </button>
      </div>
    )
  },
}))

vi.mock('@/app/AuthProvider', () => ({
  useAuth: () => ({
    me: { id: 'tea-1', role: 'TEACHER', fullName: 'Cô Lan', timezone: 'Asia/Ho_Chi_Minh' },
  }),
}))

vi.mock('./SessionDetailDrawer', () => ({
  default: () => null,
}))

vi.mock('@/lib/useMediaQuery', () => ({
  useMediaQuery: () => false,
}))

function renderCalendar() {
  const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(
    async () =>
      new Response(JSON.stringify([]), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
  )
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ScheduleCalendar />
      </MemoryRouter>
    </QueryClientProvider>,
  )
  return fetchMock
}

describe('ScheduleCalendar — datesSet range loading', () => {
  afterEach(() => {
    vi.restoreAllMocks()
    calendarMounts.count = 0
  })

  it('gọi GET /sessions kèm from, to, size=500 và giữ nguyên mount khi đổi tuần', async () => {
    const fetchMock = renderCalendar()

    await waitFor(() => {
      const urls = fetchMock.mock.calls.map(([u]) => String(u))
      expect(
        urls.some(
          (u) =>
            u.includes('/sessions?') &&
            u.includes('from=2026-12-21T00%3A00%3A00.000Z') &&
            u.includes('to=2026-12-28T00%3A00%3A00.000Z') &&
            u.includes('size=500'),
        ),
      ).toBe(true)
    })

    await userEvent.click(screen.getByRole('button', { name: 'Tuần sau' }))
    await waitFor(() => {
      const urls = fetchMock.mock.calls.map(([u]) => String(u))
      expect(
        urls.some(
          (u) =>
            u.includes('from=2026-12-28T00%3A00%3A00.000Z') &&
            u.includes('to=2027-01-04T00%3A00%3A00.000Z'),
        ),
      ).toBe(true)
    })
    expect(calendarMounts.count).toBe(1)
  })

  it('bật chỉ hiện buổi chưa chốt thì gọi outcomePending=true và bỏ from/to', async () => {
    const fetchMock = renderCalendar()
    await waitFor(() => expect(fetchMock).toHaveBeenCalled())
    fetchMock.mockClear()

    await userEvent.click(screen.getByRole('checkbox', { name: /Chỉ hiện buổi chưa chốt kết quả/ }))
    await waitFor(() => {
      const urls = fetchMock.mock.calls.map(([u]) => String(u))
      expect(
        urls.some(
          (u) => u.includes('outcomePending=true') && !u.includes('from=') && !u.includes('to='),
        ),
      ).toBe(true)
    })
  })
})
