import { afterEach, describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import StudentLearningPathPage from './StudentLearningPathPage'

vi.mock('@/app/AuthProvider', () => ({
  useAuth: () => ({ me: { id: 'stu-1', role: 'STUDENT', fullName: 'Lê Hoàng An' } }),
}))
vi.mock('./LearningPathView', () => ({ default: () => <p>Lộ trình</p> }))
vi.mock('../proficiency/GoalsPanel', () => ({ default: () => null }))
vi.mock('../proficiency/ProficiencyPanel', () => ({ default: () => null }))

function renderPage(pathStatus: number) {
  vi.spyOn(globalThis, 'fetch').mockResolvedValue(
    new Response(JSON.stringify(pathStatus === 200 ? { id: 'p-1', title: 'IELTS 6.5' } : {}), {
      status: pathStatus,
      headers: { 'Content-Type': 'application/json' },
    }),
  )
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <StudentLearningPathPage />
    </QueryClientProvider>,
  )
}

describe('StudentLearningPathPage — in lộ trình (STU-004)', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('có lộ trình: nút In / Lưu PDF mở hộp thoại in của trình duyệt', async () => {
    const print = vi.spyOn(window, 'print').mockImplementation(() => undefined)
    renderPage(200)

    await userEvent.click(await screen.findByRole('button', { name: 'In / Lưu PDF' }))

    expect(print).toHaveBeenCalledOnce()
    expect(screen.getByText('Lộ trình học tập của Lê Hoàng An')).toBeInTheDocument()
  })

  it('chưa có lộ trình: không hiện nút in', async () => {
    renderPage(404)

    expect(await screen.findByText('Lộ trình')).toBeInTheDocument()
    await new Promise((r) => setTimeout(r, 50))
    expect(screen.queryByRole('button', { name: 'In / Lưu PDF' })).not.toBeInTheDocument()
  })
})
