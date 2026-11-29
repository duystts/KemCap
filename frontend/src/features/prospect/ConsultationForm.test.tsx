import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setupServer } from 'msw/node'
import { http } from 'msw'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router'
import { prospectHandlers, resetProspectMock } from '@/mocks/handlers/prospect'
import { ConsultationForm } from './ConsultationForm'
import ConsultationPage from './ConsultationPage'

vi.mock('@/app/AuthProvider', () => ({
  useAuth: () => ({ me: { id: 'user-student-1', role: 'STUDENT', phone: '0909 000 111' } }),
}))

// Yêu cầu tư vấn của học viên (S-US4.1) trên MSW prospect.ts.
const server = setupServer(...prospectHandlers)

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
beforeEach(() => resetProspectMock())
afterEach(() => {
  cleanup()
  server.resetHandlers()
})
afterAll(() => server.close())

function wrap(ui: React.ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>{ui}</MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('ConsultationForm (S-US4.1)', () => {
  it('số điện thoại bắt buộc; khung giờ và ghi chú không bắt buộc', async () => {
    const user = userEvent.setup()
    const sent: unknown[] = []
    server.use(
      http.post('*/api/v1/consultation-requests', async ({ request }) => {
        sent.push(await request.clone().json())
        return undefined
      }),
    )
    const onCreated = vi.fn()
    wrap(<ConsultationForm onCreated={onCreated} />)

    await user.click(screen.getByRole('button', { name: 'Gửi yêu cầu tư vấn' }))
    expect(screen.getByText('Vui lòng nhập số điện thoại.')).toBeInTheDocument()
    expect(screen.getByLabelText(/Số điện thoại/)).toHaveAttribute('aria-invalid', 'true')
    expect(sent).toHaveLength(0)

    await user.type(screen.getByLabelText(/Số điện thoại/), 'abc')
    await user.click(screen.getByRole('button', { name: 'Gửi yêu cầu tư vấn' }))
    expect(screen.getByText(/chỉ gồm chữ số/)).toBeInTheDocument()

    await user.clear(screen.getByLabelText(/Số điện thoại/))
    await user.type(screen.getByLabelText(/Số điện thoại/), '0901 234 567')
    await user.click(screen.getByRole('button', { name: 'Gửi yêu cầu tư vấn' }))
    await vi.waitFor(() => expect(onCreated).toHaveBeenCalled())
    expect(sent).toEqual([{ phone: '0901 234 567' }])
  })

  it('gửi kèm khung giờ và ghi chú; điền sẵn số điện thoại từ hồ sơ', async () => {
    const user = userEvent.setup()
    const sent: unknown[] = []
    server.use(
      http.post('*/api/v1/consultation-requests', async ({ request }) => {
        sent.push(await request.clone().json())
        return undefined
      }),
    )
    const onCreated = vi.fn()
    wrap(<ConsultationForm defaultPhone="0909 000 111" onCreated={onCreated} />)
    expect(screen.getByLabelText(/Số điện thoại/)).toHaveValue('0909 000 111')
    await user.type(screen.getByLabelText(/Khung giờ/), 'Tối thứ 3')
    await user.type(screen.getByLabelText(/Ghi chú/), 'Muốn thi IELTS')
    await user.click(screen.getByRole('button', { name: 'Gửi yêu cầu tư vấn' }))
    await vi.waitFor(() => expect(onCreated).toHaveBeenCalled())
    expect(sent).toEqual([
      { phone: '0909 000 111', preferredTime: 'Tối thứ 3', note: 'Muốn thi IELTS' },
    ])
  })

  it('409 CONSULTATION_OPEN_EXISTS → hiện yêu cầu đang mở', async () => {
    const user = userEvent.setup()
    // gửi một yêu cầu trước (mock giữ trạng thái), rồi form mới gửi lần nữa
    const first = vi.fn()
    wrap(<ConsultationForm defaultPhone="0909 000 111" onCreated={first} />)
    await user.type(screen.getByLabelText(/Khung giờ/), 'Sáng chủ nhật')
    await user.click(screen.getByRole('button', { name: 'Gửi yêu cầu tư vấn' }))
    await vi.waitFor(() => expect(first).toHaveBeenCalled())
    cleanup()

    wrap(<ConsultationForm defaultPhone="0911 222 333" />)
    await user.click(screen.getByRole('button', { name: 'Gửi yêu cầu tư vấn' }))
    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('đang được xử lý')
    expect(within(alert).getByRole('heading', { name: 'Yêu cầu đang mở' })).toBeInTheDocument()
    expect(within(alert).getByText('Sáng chủ nhật')).toBeInTheDocument()
    expect(within(alert).getByText('Mới')).toBeInTheDocument()
  })
})

describe('ConsultationPage', () => {
  it('chưa có yêu cầu → form điền sẵn số từ hồ sơ; gửi xong hiện yêu cầu đang mở', async () => {
    const user = userEvent.setup()
    wrap(<ConsultationPage />)
    const phone = await screen.findByLabelText(/Số điện thoại/)
    expect(phone).toHaveValue('0909 000 111')
    await user.click(screen.getByRole('button', { name: 'Gửi yêu cầu tư vấn' }))
    expect(await screen.findByRole('heading', { name: 'Yêu cầu đang mở' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Gửi yêu cầu tư vấn' })).not.toBeInTheDocument()
  })
})
