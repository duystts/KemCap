import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router'
import { setAccessToken } from '@/lib/api/client'
import {
  resetTestsAssignmentMock,
  seedTestAssignment,
  testsAssignmentHandlers,
} from '@/mocks/handlers/tests-assignment'
import StudentAssignmentsPanel from './StudentAssignmentsPanel'

// FR-S25, S-US5.2: lần giao ở hồ sơ học viên, hủy khi chưa có lượt làm.
const deleted: string[] = []
const server = setupServer(
  http.delete('*/api/v1/test-assignments/:id', ({ params }) => {
    deleted.push(String(params.id))
  }),
  ...testsAssignmentHandlers,
)

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
beforeEach(() => {
  resetTestsAssignmentMock()
  deleted.length = 0
  setAccessToken('mock-token-user-teacher-1')
})
afterEach(() => {
  cleanup()
  server.resetHandlers()
  vi.restoreAllMocks()
})
afterAll(() => {
  setAccessToken(null)
  server.close()
})

function renderPanel(viewerId = 'user-teacher-1', isAdmin = false) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <StudentAssignmentsPanel studentId="user-student-1" viewerId={viewerId} isAdmin={isAdmin} />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('StudentAssignmentsPanel', () => {
  it('liệt kê lần giao; chỉ lần chưa có lượt làm mới hủy được, bài đã nộp có link tới bài làm', async () => {
    renderPanel()
    const table = await screen.findByRole('table', { name: 'Lần giao bài kiểm tra' })
    const open = within(table).getByRole('row', { name: /Kiểm tra Unit 3/ })
    const done = within(table).getByRole('row', { name: /Kiểm tra tổng hợp giữa khóa/ })
    expect(within(open).getByText('Chưa làm')).toBeInTheDocument()
    expect(within(done).getByText('7,5/10')).toBeInTheDocument()
    expect(within(done).getByText('Nộp trễ')).toBeInTheDocument()
    expect(within(done).queryByRole('button', { name: 'Hủy giao' })).toBeNull()
    expect(within(done).getByRole('link', { name: 'Xem bài làm' })).toHaveAttribute(
      'href',
      '/teacher/grading/att-asg-done',
    )

    vi.spyOn(window, 'confirm').mockReturnValue(true)
    await userEvent.click(within(open).getByRole('button', { name: 'Hủy giao' }))
    expect(await within(open).findByText('Đã hủy')).toBeInTheDocument()
    expect(deleted).toEqual(['asg-open'])
  })

  it('giáo viên không hủy được lần do người khác giao; giáo vụ thì được', async () => {
    seedTestAssignment({
      id: 'asg-admin',
      testTitle: 'Bài giáo vụ giao',
      assignedBy: 'user-admin-1',
    })
    renderPanel()
    const row = await screen.findByRole('row', { name: /Bài giáo vụ giao/ })
    expect(within(row).queryByRole('button', { name: 'Hủy giao' })).toBeNull()

    cleanup()
    renderPanel('user-admin-1', true)
    const asAdmin = await screen.findByRole('row', { name: /Bài giáo vụ giao/ })
    expect(within(asAdmin).getByRole('button', { name: 'Hủy giao' })).toBeInTheDocument()
  })

  it('nút "Giao bài kiểm tra" mở hộp thoại giao bài', async () => {
    server.use(http.get('*/api/v1/tests', () => HttpResponse.json([])))
    renderPanel()
    await userEvent.click(await screen.findByRole('button', { name: 'Giao bài kiểm tra' }))
    expect(screen.getByRole('dialog', { name: 'Giao bài kiểm tra' })).toBeInTheDocument()
  })
})
