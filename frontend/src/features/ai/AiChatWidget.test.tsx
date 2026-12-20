import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { aiHandlers } from '@/mocks/handlers/ai'
import { AiChatWidget } from './AiChatWidget'

const server = setupServer(...aiHandlers)

beforeAll(() => server.listen())
afterEach(() => {
  cleanup()
  server.resetHandlers()
})
afterAll(() => server.close())

describe('AiChatWidget (RAG hỏi đáp website)', () => {
  it('mở widget, gửi câu hỏi gợi ý và hiển thị câu trả lời kèm nguồn tài liệu', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    const user = userEvent.setup()
    render(
      <QueryClientProvider client={client}>
        <AiChatWidget />
      </QueryClientProvider>,
    )

    await user.click(screen.getByRole('button', { name: 'Mở trợ lý AI' }))
    expect(screen.getByRole('region', { name: 'Trợ lý AI hỏi đáp website' })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Chính sách hủy buổi học như thế nào?' }))

    expect(
      await screen.findByText(/Học viên có thể hủy hoặc đổi lịch trước 12 giờ/),
    ).toBeInTheDocument()
    expect(screen.getByText(/Nguồn: Chính sách hủy và đổi buổi học/)).toBeInTheDocument()
  })
})
