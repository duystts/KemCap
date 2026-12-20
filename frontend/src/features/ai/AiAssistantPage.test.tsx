import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router'
import { aiHandlers } from '@/mocks/handlers/ai'
import AiAssistantPage from './AiAssistantPage'

const server = setupServer(...aiHandlers)

beforeAll(() => server.listen())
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
        <AiAssistantPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('AiAssistantPage (Kế hoạch AI & Từ vựng CEFR-J)', () => {
  it('tạo kế hoạch phát triển từ test đầu vào và phân tích từ vựng có mini-quiz', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.click(screen.getByRole('button', { name: 'Tạo kế hoạch từ test đầu vào' }))
    expect(await screen.findByText('Lộ trình đề xuất: A2 → B1')).toBeInTheDocument()
    expect(screen.getByText('Chặng 1: Vá lỗ hổng ngữ pháp cơ bản')).toBeInTheDocument()
    expect(screen.getByText('Gói học gợi ý phù hợp với lộ trình')).toBeInTheDocument()
    expect(screen.getByText(/IELTS 24 buổi/i)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /Trợ lý từ vựng CEFR-J/ }))
    await user.type(screen.getByLabelText('Từ tiếng Anh cần tra'), 'resilient')
    await user.click(screen.getByRole('button', { name: 'Phân tích từ vựng' }))

    expect(await screen.findByText('CEFR-J: B2')).toBeInTheDocument()
    expect(screen.getByText('kiên cường, nhanh chóng phục hồi sau khó khăn')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Kiên cường, mau hồi phục' }))
    expect(screen.getByRole('button', { name: 'Kiên cường, mau hồi phục' })).toHaveClass(
      'border-emerald-500',
    )
  })
})
