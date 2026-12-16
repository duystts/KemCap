import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes, useParams } from 'react-router'
import { setAccessToken } from '@/lib/api/client'
import {
  MOCK_STUDENT_ID,
  resetTestsTakingMock,
  seedAttempt,
  setPlacementMock,
  testsTakingHandlers,
} from '@/mocks/handlers/tests-taking'
import PlacementPage from './PlacementPage'

// S-US3.1, S-US3.8, US3 Acceptance 6–7.
const server = setupServer(...testsTakingHandlers)

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
beforeEach(() => {
  resetTestsTakingMock()
  setAccessToken(`mock-token-${MOCK_STUDENT_ID}`)
})
afterEach(() => {
  cleanup()
  server.resetHandlers()
})
afterAll(() => {
  setAccessToken(null)
  server.close()
})

function AttemptStub() {
  const { id } = useParams()
  return <p>Trang làm bài {id}</p>
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/student/placement']}>
        <Routes>
          <Route path="/student/placement" element={<PlacementPage />} />
          <Route path="/student/attempts/:id" element={<AttemptStub />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('PlacementPage', () => {
  it('có bài: hiện tên, thời gian, số câu, ghi chú sơ bộ; bấm Bắt đầu thì vào trang làm bài', async () => {
    const user = userEvent.setup()
    renderPage()
    expect(
      await screen.findByRole('heading', { name: 'Test thử trình độ tiếng Anh' }),
    ).toBeInTheDocument()
    expect(screen.getByText(/20 phút/)).toBeInTheDocument()
    expect(screen.getByText(/10 câu/)).toBeInTheDocument()
    expect(screen.getByText(/kết quả sơ bộ/i)).toBeInTheDocument()
    // hướng dẫn của bài (S-US3.1 AC3, review B3b F6)
    expect(
      screen.getByText('Làm lần lượt từng phần. Câu trả lời được lưu tự động.'),
    ).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Bắt đầu làm bài' }))
    expect(await screen.findByText('Trang làm bài att-1')).toBeInTheDocument()
  })

  it('available=false: thông báo chưa có bài và nút Yêu cầu tư vấn', async () => {
    setPlacementMock({ available: false })
    renderPage()
    expect(await screen.findByText(/Hiện chưa có bài test thử trình độ/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Yêu cầu tư vấn' })).toHaveAttribute(
      'href',
      '/student/consultation',
    )
    expect(screen.queryByRole('button', { name: 'Bắt đầu làm bài' })).toBeNull()
  })

  it('canStart=false: hiện ngày được làm lại và link kết quả gần nhất', async () => {
    seedAttempt({
      id: 'att-last',
      status: 'COMPLETED',
      submittedAt: '2026-11-20T03:00:00Z',
    })
    setPlacementMock({
      canStart: false,
      nextAllowedAt: '2026-12-20T03:00:00Z',
      lastAttemptId: 'att-last',
    })
    renderPage()
    expect(await screen.findByText(/20\/12\/2026/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Xem kết quả gần nhất' })).toHaveAttribute(
      'href',
      '/student/attempts/att-last/result',
    )
    expect(screen.queryByRole('button', { name: 'Bắt đầu làm bài' })).toBeNull()
  })

  it('có lượt đang làm dở: nút Tiếp tục làm bài', async () => {
    seedAttempt({ id: 'att-open' })
    renderPage()
    expect(await screen.findByRole('link', { name: 'Tiếp tục làm bài' })).toHaveAttribute(
      'href',
      '/student/attempts/att-open',
    )
    expect(screen.queryByRole('button', { name: 'Bắt đầu làm bài' })).toBeNull()
  })

  it('bài công khai bị gỡ khi còn lượt dở: vẫn có Tiếp tục làm bài và kết quả gần nhất (review B3b F6)', async () => {
    seedAttempt({ id: 'att-open' })
    setPlacementMock({ available: false, lastAttemptId: 'att-old' })
    renderPage()
    expect(await screen.findByRole('link', { name: 'Tiếp tục làm bài' })).toHaveAttribute(
      'href',
      '/student/attempts/att-open',
    )
    expect(screen.getByRole('link', { name: 'Xem kết quả gần nhất' })).toHaveAttribute(
      'href',
      '/student/attempts/att-old/result',
    )
    expect(screen.queryByRole('button', { name: 'Bắt đầu làm bài' })).toBeNull()
  })

  it('chọn mục tiêu (Aim) và mức tự đánh giá: cập nhật preview đề đã điều chỉnh và gửi kèm khi bắt đầu', async () => {
    const user = userEvent.setup()
    renderPage()
    await screen.findByRole('heading', { name: 'Test thử trình độ tiếng Anh' })

    await user.click(screen.getByRole('button', { name: /Luyện thi IELTS/i }))
    await user.click(screen.getByRole('button', { name: 'Cơ bản' }))

    expect(await screen.findByText(/lọc từ 10 câu/i)).toBeInTheDocument()
    expect(screen.getByText(/8 câu/)).toBeInTheDocument()
    expect(screen.getByText('16 phút')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Bắt đầu làm bài' }))
    expect(await screen.findByText('Trang làm bài att-1')).toBeInTheDocument()
  })
})
