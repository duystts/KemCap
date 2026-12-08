import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes, useParams } from 'react-router'
import { setAccessToken } from '@/lib/api/client'
import {
  resetTestsAssignmentMock,
  seedTestAssignment,
  testsAssignmentHandlers,
} from '@/mocks/handlers/tests-assignment'
import { MOCK_STUDENT_ID, resetTestsTakingMock } from '@/mocks/handlers/tests-taking'
import MyAssignedTestsPage from './MyAssignedTestsPage'

// FR-S25, FR-S26; S-US5.2 AC1, S-US5.3, S-US5.5.
let startCalls: string[] = []
const server = setupServer(
  http.post('*/api/v1/test-assignments/:id/attempts', ({ params }) => {
    startCalls.push(String(params.id))
  }),
  ...testsAssignmentHandlers,
)

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
beforeEach(() => {
  resetTestsTakingMock()
  resetTestsAssignmentMock()
  startCalls = []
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

function AttemptRoute() {
  const { id } = useParams()
  return <p>Trang làm bài {id}</p>
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/student/tests']}>
        <Routes>
          <Route path="/student/tests" element={<MyAssignedTestsPage />} />
          <Route path="/student/attempts/:id" element={<AttemptRoute />} />
          <Route path="/student/attempts/:id/result" element={<p>Trang kết quả</p>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('MyAssignedTestsPage', () => {
  it('liệt kê bài được giao với hạn làm, trạng thái, nhãn Nộp trễ và điểm 0–10', async () => {
    renderPage()
    const open = await screen.findByRole('article', { name: 'Kiểm tra Unit 3' })
    expect(within(open).getByText(/Hạn làm/)).toBeInTheDocument()
    expect(within(open).getByText('Chưa làm')).toBeInTheDocument()
    expect(within(open).getByRole('button', { name: 'Làm bài' })).toBeInTheDocument()
    expect(within(open).queryByText('Nộp trễ')).toBeNull()

    const done = screen.getByRole('article', { name: 'Kiểm tra tổng hợp giữa khóa' })
    expect(within(done).getByText('Đã có điểm')).toBeInTheDocument()
    expect(within(done).getByText('Nộp trễ')).toBeInTheDocument()
    expect(within(done).getByText('7,5/10')).toBeInTheDocument()
    expect(within(done).getByRole('link', { name: 'Xem kết quả' })).toHaveAttribute(
      'href',
      '/student/attempts/att-asg-done/result',
    )
    expect(within(done).queryByRole('button', { name: 'Làm bài' })).toBeNull()
  })

  it('bấm "Làm bài" gọi POST /test-assignments/{id}/attempts rồi tới trang làm bài', async () => {
    renderPage()
    const open = await screen.findByRole('article', { name: 'Kiểm tra Unit 3' })
    await userEvent.click(within(open).getByRole('button', { name: 'Làm bài' }))
    expect(await screen.findByText('Trang làm bài att-asg-open')).toBeInTheDocument()
    expect(startCalls).toEqual(['asg-open'])
  })

  it('bài đang làm dở hiện "Tiếp tục làm bài"; quá hạn chưa nộp có cảnh báo', async () => {
    seedTestAssignment({
      id: 'asg-late',
      testTitle: 'Bài nghe tuần 4',
      dueAt: new Date(Date.now() - 3_600_000).toISOString(),
      attemptId: 'att-x',
      attemptStatus: 'IN_PROGRESS',
    })
    renderPage()
    const card = await screen.findByRole('article', { name: 'Bài nghe tuần 4' })
    expect(within(card).getByRole('button', { name: 'Tiếp tục làm bài' })).toBeInTheDocument()
    expect(within(card).getByText(/Đã quá hạn/)).toBeInTheDocument()
  })

  it('chưa có bài nào thì báo trống', async () => {
    server.use(http.get('*/api/v1/me/test-assignments', () => HttpResponse.json([])))
    renderPage()
    expect(await screen.findByText(/Bạn chưa được giao bài kiểm tra nào/)).toBeInTheDocument()
  })

  it('lượt đã nộp ở phiên khác (409 ATTEMPT_CLOSED) thì chuyển tới kết quả', async () => {
    server.use(
      http.post('*/api/v1/test-assignments/:id/attempts', () =>
        HttpResponse.json(
          {
            status: 409,
            code: 'ATTEMPT_CLOSED',
            detail: 'Lượt làm bài đã nộp',
            attemptId: 'att-closed',
          },
          { status: 409 },
        ),
      ),
    )
    renderPage()
    const open = await screen.findByRole('article', { name: 'Kiểm tra Unit 3' })
    await userEvent.click(within(open).getByRole('button', { name: 'Làm bài' }))
    expect(await screen.findByText('Trang kết quả')).toBeInTheDocument()
  })
})
