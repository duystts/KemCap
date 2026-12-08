import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest'
import { cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setupServer } from 'msw/node'
import { http, HttpResponse } from 'msw'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router'
import { prospectHandlers, resetProspectMock } from '@/mocks/handlers/prospect'
import ConsultationsPage from './ConsultationsPage'

// Trang yêu cầu tư vấn của giáo vụ (S-US4.2) trên MSW prospect.ts.
const server = setupServer(...prospectHandlers)

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
beforeEach(() => resetProspectMock())
afterEach(() => {
  cleanup()
  server.resetHandlers()
})
afterAll(() => server.close())

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ConsultationsPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const rows = () =>
  within(screen.getByRole('list', { name: 'Danh sách yêu cầu tư vấn' })).getAllByRole('listitem')

describe('ConsultationsPage (S-US4.2)', () => {
  it('mặc định lọc "Mới"; đổi sang Đã liên hệ / Đã đóng', async () => {
    const user = userEvent.setup()
    renderPage()
    expect(await screen.findByRole('link', { name: 'Phạm Minh Anh' })).toBeInTheDocument()
    expect(rows()).toHaveLength(1)
    expect(screen.getByRole('button', { name: 'Mới', pressed: true })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Đã liên hệ' }))
    expect(await screen.findByRole('link', { name: 'Lê Hoàng Nam' })).toBeInTheDocument()
    expect(screen.getByText('Đã gọi, hẹn gọi lại cuối tuần')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Đã đóng' }))
    expect(await screen.findByRole('link', { name: 'Trần Thu Hà' })).toBeInTheDocument()
    // yêu cầu đã đóng không còn nút xử lý
    expect(screen.queryByRole('button', { name: /Đóng yêu cầu/ })).not.toBeInTheDocument()
  })

  it('mỗi dòng có thông tin người gửi và kết quả test thử qua proficiency', async () => {
    const user = userEvent.setup()
    renderPage()
    const row = (await screen.findByRole('link', { name: 'Phạm Minh Anh' })).closest('li')!
    expect(within(row).getByText('minhanh@example.com')).toBeInTheDocument()
    expect(within(row).getByText('0901 234 567')).toBeInTheDocument()
    expect(within(row).getByText('Tối thứ 3, thứ 5')).toBeInTheDocument()
    expect(await within(row).findByText(/Nghe A2 · Đọc B1/)).toBeInTheDocument()
    expect(within(row).getByText('Chủ đề yếu: Giới từ')).toBeInTheDocument()
    expect(within(row).getByRole('link', { name: 'Phạm Minh Anh' })).toHaveAttribute(
      'href',
      '/admin/students/user-prospect-tested',
    )

    await user.click(screen.getByRole('button', { name: 'Đã liên hệ' }))
    const untested = (await screen.findByRole('link', { name: 'Lê Hoàng Nam' })).closest('li')!
    expect(await within(untested).findByText('Chưa làm test thử')).toBeInTheDocument()
  })

  it('cập nhật trạng thái kèm ghi chú', async () => {
    const user = userEvent.setup()
    const sent: unknown[] = []
    server.use(
      http.patch('*/api/v1/consultation-requests/:id', async ({ request }) => {
        sent.push(await request.clone().json())
        return undefined
      }),
    )
    renderPage()
    await screen.findByRole('link', { name: 'Phạm Minh Anh' })
    await user.type(
      screen.getByLabelText('Ghi chú xử lý cho Phạm Minh Anh'),
      'Đã gọi, mời làm test',
    )
    await user.click(screen.getByRole('button', { name: 'Đánh dấu đã liên hệ Phạm Minh Anh' }))
    await waitFor(() =>
      expect(screen.queryByRole('link', { name: 'Phạm Minh Anh' })).not.toBeInTheDocument(),
    )
    expect(sent).toEqual([{ status: 'CONTACTED', handlerNote: 'Đã gọi, mời làm test' }])

    await user.click(screen.getByRole('button', { name: 'Đã liên hệ' }))
    const row = (await screen.findByRole('link', { name: 'Phạm Minh Anh' })).closest('li')!
    // ghi chú được nối thêm kèm mốc thời gian (review U7 F7)
    expect(within(row).getByText(/\] Đã gọi, mời làm test$/)).toBeInTheDocument()
    // đã liên hệ thì chỉ còn đóng
    expect(
      within(row).queryByRole('button', { name: /Đánh dấu đã liên hệ/ }),
    ).not.toBeInTheDocument()
    await user.click(within(row).getByRole('button', { name: 'Đóng yêu cầu của Phạm Minh Anh' }))
    await waitFor(() => expect(sent).toHaveLength(2))
    expect(sent[1]).toEqual({ status: 'CLOSED' })
  })

  it('học viên đã ẩn danh: không có ô ghi chú, vẫn đóng được (review U7 F7)', async () => {
    const user = userEvent.setup()
    const sent: unknown[] = []
    server.use(
      http.get('*/api/v1/consultation-requests', () =>
        HttpResponse.json([
          {
            id: 'consult-anon',
            studentId: 'user-anon',
            studentName: 'Học viên đã ẩn danh',
            studentEmail: null,
            studentAnonymized: true,
            phone: null,
            preferredTime: null,
            note: null,
            status: 'NEW',
            handledBy: null,
            handledAt: null,
            handlerNote: null,
            createdAt: '2026-11-21T02:00:00Z',
          },
        ]),
      ),
      http.patch('*/api/v1/consultation-requests/:id', async ({ request }) => {
        sent.push(await request.clone().json())
        return HttpResponse.json({})
      }),
    )
    renderPage()
    expect(await screen.findByText('Học viên đã ẩn danh, không lưu ghi chú.')).toBeInTheDocument()
    expect(screen.queryByLabelText(/Ghi chú xử lý cho/)).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Đóng yêu cầu của Học viên đã ẩn danh' }))
    await waitFor(() => expect(sent).toEqual([{ status: 'CLOSED' }]))
  })
})
