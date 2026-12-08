import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router'
import {
  resetTestsTakingMock,
  seedAttempt,
  testsTakingHandlers,
} from '@/mocks/handlers/tests-taking'
import ProficiencyPanel from './ProficiencyPanel'

// FR-S19, FR-S31; S-US3.9, S-US3.12 AC5: khối sơ bộ có chủ đề yếu và mức từ vựng.
const server = setupServer(...testsTakingHandlers)

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
beforeEach(() => resetTestsTakingMock())
afterEach(() => {
  cleanup()
  server.resetHandlers()
})
afterAll(() => server.close())

const one = (id: string) => ({ selectedOptionIds: [id], textAnswer: null })

function renderPanel(studentId: string, attemptHref?: (attemptId: string) => string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ProficiencyPanel studentId={studentId} canEdit={false} attemptHref={attemptHref} />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('ProficiencyPanel — khối trình độ sơ bộ', () => {
  it('hiện nguồn, ngày làm, mức theo kỹ năng, chủ đề yếu và mức từ vựng', async () => {
    seedAttempt({
      id: 'att-pre',
      studentId: 'stu-9',
      status: 'AWAITING_GRADING',
      submittedAt: '2026-11-24T03:00:00Z',
      answers: { q1: one('q1-o1'), q2: one('q2-o1'), q3: one('q3-o3'), q8: one('q8-o2') },
      unknownWords: { q8: ['harbour'] },
    })
    renderPanel('stu-9')
    const block = await screen.findByRole('region', { name: 'Trình độ sơ bộ (test thử)' })
    expect(block).toHaveTextContent('Nguồn: Test thử trình độ')
    expect(block).toHaveTextContent('24/11/2026')
    expect(block).toHaveTextContent(/chưa phải kiểm tra đầu vào chính thức/)
    const skills = within(block).getByRole('list', { name: 'Mức theo kỹ năng' })
    expect(within(skills).getByText('Viết').parentElement).toHaveTextContent('Đang chờ chấm')
    expect(within(skills).getByText('Nói').parentElement).toHaveTextContent('Chưa đánh giá')
    const weak = within(block).getByRole('list', { name: 'Chủ đề yếu' })
    expect(within(weak).getByText('Giới từ — sai 2/3')).toBeInTheDocument()
    expect(block).toHaveTextContent(/Mức từ vựng ước lượng\s*B1/)
  })

  it('link "Xem bài làm" tới trang bài làm của nhân sự (review B3b F3)', async () => {
    seedAttempt({
      id: 'att-pre2',
      studentId: 'stu-10',
      status: 'AWAITING_GRADING',
      submittedAt: '2026-11-24T03:00:00Z',
    })
    renderPanel('stu-10', (id) => `/teacher/grading/${id}`)
    const block = await screen.findByRole('region', { name: 'Trình độ sơ bộ (test thử)' })
    expect(within(block).getByRole('link', { name: 'Xem bài làm' })).toHaveAttribute(
      'href',
      '/teacher/grading/att-pre2',
    )
  })

  it('chưa làm test thử thì không có khối sơ bộ', async () => {
    renderPanel('stu-none')
    expect(await screen.findByText('Chưa có kết quả đánh giá năng lực')).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Trình độ sơ bộ (test thử)' })).toBeNull()
  })
})
