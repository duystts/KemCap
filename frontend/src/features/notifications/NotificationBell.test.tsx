import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { NotificationBell } from './NotificationBell'

// 003 (FR-P09, FR-P14): thông báo bản nháp / lộ trình đã duyệt có nhãn chữ và link đúng trang
const items = [
  {
    id: 'n-1',
    type: 'PATH_DRAFT_READY',
    title: 'Có bản nháp lộ trình cho Nguyễn Văn A',
    body: 'Hệ thống đã lập bản nháp từ kết quả test đầu vào. Bấm để xem, sửa và duyệt.',
    link: '/teacher/students/s-1?tab=path',
    readAt: null,
    createdAt: new Date().toISOString(),
  },
  {
    id: 'n-2',
    type: 'LEARNING_PATH_APPROVED',
    title: 'Lộ trình học của bạn đã sẵn sàng',
    body: 'Lộ trình học lập từ kết quả test đầu vào của bạn đã được duyệt. Bấm để xem.',
    link: '/student/learning-path',
    readAt: null,
    createdAt: new Date().toISOString(),
  },
  {
    id: 'n-3',
    type: 'SESSION_BOOKED',
    title: 'Đặt lịch học thành công',
    link: '/student/schedule',
    readAt: null,
    createdAt: new Date().toISOString(),
  },
]

const read: string[] = []

const server = setupServer(
  http.get('*/api/v1/notifications', () =>
    HttpResponse.json({
      items,
      totalElements: items.length,
      totalPages: 1,
      page: 0,
      size: 20,
      unreadCount: items.length,
    }),
  ),
  http.post('*/api/v1/notifications/:id/read', ({ params }) => {
    read.push(String(params.id))
    return new HttpResponse(null, { status: 200 })
  }),
)

beforeAll(() => server.listen())
afterEach(() => {
  server.resetHandlers()
  read.length = 0
})
afterAll(() => server.close())

function LocationProbe() {
  const location = useLocation()
  return <p data-testid="location">{location.pathname + location.search}</p>
}

function renderBell() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/home']}>
        <NotificationBell />
        <Routes>
          <Route path="*" element={<LocationProbe />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('NotificationBell — thông báo lộ trình 003', () => {
  it('hiện nhãn chữ cho loại bản nháp và lộ trình đã duyệt, không gắn nhãn loại khác', async () => {
    renderBell()
    await userEvent.click(screen.getByRole('button', { name: 'Thông báo' }))

    expect(await screen.findByText('Có bản nháp lộ trình cho Nguyễn Văn A')).toBeInTheDocument()
    expect(screen.getByText('Bản nháp lộ trình')).toBeInTheDocument()
    expect(screen.getByText('Lộ trình học')).toBeInTheDocument()
    expect(screen.getByText('Đặt lịch học thành công')).toBeInTheDocument()
  })

  it('bấm thông báo bản nháp mở hồ sơ học viên ở tab Lộ trình', async () => {
    renderBell()
    await userEvent.click(screen.getByRole('button', { name: 'Thông báo' }))
    await userEvent.click(await screen.findByText('Có bản nháp lộ trình cho Nguyễn Văn A'))

    expect(screen.getByTestId('location')).toHaveTextContent('/teacher/students/s-1?tab=path')
  })

  it('bấm thông báo lộ trình đã duyệt mở trang lộ trình của học viên', async () => {
    renderBell()
    await userEvent.click(screen.getByRole('button', { name: 'Thông báo' }))
    await userEvent.click(await screen.findByText('Lộ trình học của bạn đã sẵn sàng'))

    expect(screen.getByTestId('location')).toHaveTextContent('/student/learning-path')
  })
})
