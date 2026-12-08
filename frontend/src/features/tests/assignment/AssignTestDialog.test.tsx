import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { setAccessToken } from '@/lib/api/client'
import type { TestSummary } from '@/lib/api/types'
import {
  resetTestsAssignmentMock,
  testsAssignmentHandlers,
} from '@/mocks/handlers/tests-assignment'
import AssignTestDialog from './AssignTestDialog'

// FR-S25, S-US5.2 (AC1, AC3, AC4), M-2.
const summary = (
  id: string,
  title: string,
  purpose: TestSummary['purpose'],
  status: TestSummary['status'] = 'PUBLISHED',
): TestSummary => ({
  id,
  title,
  purpose,
  status,
  scope: 'LIBRARY',
  ownerId: 'user-admin-1',
  currentVersionNumber: status === 'DRAFT' ? null : 1,
  hasDraft: false,
  updatedAt: '2026-11-20T00:00:00Z',
})

const TESTS: TestSummary[] = [
  summary('test-unit3', 'Kiểm tra Unit 3', 'TEACHING'),
  summary('test-tonghop', 'Kiểm tra tổng hợp giữa khóa', 'BOTH'),
  summary('test-placement', 'Test đầu vào tổng hợp', 'PLACEMENT'),
  summary('test-nhap', 'Bài nháp', 'TEACHING', 'DRAFT'),
  summary('test-go', 'Bài đã gỡ', 'TEACHING', 'UNPUBLISHED'),
]

/** Một năm sau thời điểm chạy test, dạng `datetime-local`. */
const FUTURE = `${new Date().getFullYear() + 1}-06-01T18:00`

let requestedTests: string | null = null
const server = setupServer(
  http.get('*/api/v1/tests', ({ request }) => {
    requestedTests = request.url
    return HttpResponse.json(TESTS)
  }),
  ...testsAssignmentHandlers,
)

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
beforeEach(() => {
  resetTestsAssignmentMock()
  requestedTests = null
  setAccessToken('mock-token-user-teacher-1')
})
afterEach(() => {
  cleanup()
  server.resetHandlers()
})
afterAll(() => {
  setAccessToken(null)
  server.close()
})

function renderDialog(onClose = vi.fn()) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <AssignTestDialog studentId="user-student-1" onClose={onClose} />
    </QueryClientProvider>,
  )
  return onClose
}

describe('AssignTestDialog', () => {
  it('chỉ liệt kê bài đã xuất bản có mục đích Dạy học hoặc Cả hai', async () => {
    renderDialog()
    expect(await screen.findByRole('option', { name: /Kiểm tra Unit 3/ })).toBeInTheDocument()
    expect(screen.getByRole('option', { name: /Kiểm tra tổng hợp giữa khóa/ })).toBeInTheDocument()
    expect(screen.queryByRole('option', { name: /Test đầu vào/ })).toBeNull()
    expect(screen.queryByRole('option', { name: /Bài nháp/ })).toBeNull()
    expect(screen.queryByRole('option', { name: /Bài đã gỡ/ })).toBeNull()
    expect(requestedTests).toContain('status=PUBLISHED')
  })

  it('ô "Cho xem đáp án" chỉ bật với bài Dạy học', async () => {
    renderDialog()
    const select = await screen.findByLabelText('Bài kiểm tra')
    await screen.findByRole('option', { name: /Kiểm tra Unit 3/ })
    const reveal = screen.getByRole('checkbox', { name: /Cho xem đáp án/ })
    expect(reveal).toBeDisabled()

    await userEvent.selectOptions(select, 'test-unit3')
    expect(reveal).toBeEnabled()
    await userEvent.click(reveal)
    expect(reveal).toBeChecked()

    await userEvent.selectOptions(select, 'test-tonghop')
    expect(reveal).toBeDisabled()
    expect(reveal).not.toBeChecked()
    expect(screen.getByText(/Chỉ bài mục đích Dạy học/)).toBeInTheDocument()
  })

  it('giao bài kèm hạn làm và cho xem đáp án rồi đóng hộp thoại', async () => {
    let sent: unknown = null
    server.use(
      http.post('*/api/v1/test-assignments', async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json({ id: 'asg-new' }, { status: 201 })
      }),
    )
    const onClose = renderDialog()
    await screen.findByRole('option', { name: /Kiểm tra Unit 3/ })
    await userEvent.selectOptions(screen.getByLabelText('Bài kiểm tra'), 'test-unit3')
    fireEvent.change(screen.getByLabelText(/Hạn làm/), { target: { value: FUTURE } })
    await userEvent.click(screen.getByRole('checkbox', { name: /Cho xem đáp án/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Giao bài' }))

    await waitFor(() => expect(onClose).toHaveBeenCalled())
    expect(sent).toEqual({
      testId: 'test-unit3',
      studentId: 'user-student-1',
      dueAt: new Date(FUTURE).toISOString(),
      revealAnswers: true,
    })
  })

  it('422 REVEAL_NOT_ALLOWED hiện thông điệp, không đóng hộp thoại', async () => {
    server.use(
      http.post('*/api/v1/test-assignments', () =>
        HttpResponse.json(
          {
            status: 422,
            code: 'REVEAL_NOT_ALLOWED',
            detail: 'Chỉ bài mục đích Dạy học mới được cho xem đáp án',
          },
          { status: 422 },
        ),
      ),
    )
    const onClose = renderDialog()
    await screen.findByRole('option', { name: /Kiểm tra Unit 3/ })
    await userEvent.selectOptions(screen.getByLabelText('Bài kiểm tra'), 'test-unit3')
    await userEvent.click(screen.getByRole('checkbox', { name: /Cho xem đáp án/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Giao bài' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Chỉ bài mục đích Dạy học mới được cho xem đáp án',
    )
    expect(onClose).not.toHaveBeenCalled()
  })

  it('hạn làm đã qua: báo lỗi tiếng Việt ngay ở client, không gửi request (review U8 F7)', async () => {
    let posted = false
    server.use(
      http.post('*/api/v1/test-assignments', () => {
        posted = true
        return HttpResponse.json({ id: 'asg-new' }, { status: 201 })
      }),
    )
    const onClose = renderDialog()
    await screen.findByRole('option', { name: /Kiểm tra Unit 3/ })
    await userEvent.selectOptions(screen.getByLabelText('Bài kiểm tra'), 'test-unit3')
    const due = screen.getByLabelText(/Hạn làm/)
    expect(due).toHaveAttribute('min')
    fireEvent.change(due, { target: { value: '2020-01-01T08:00' } })
    await userEvent.click(screen.getByRole('button', { name: 'Giao bài' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Hạn làm phải sau thời điểm hiện tại.',
    )
    expect(due).toHaveAttribute('aria-invalid', 'true')
    expect(posted).toBe(false)
    expect(onClose).not.toHaveBeenCalled()
  })

  it('Esc đóng hộp thoại; Tab vòng trong hộp thoại (review U8 F7)', async () => {
    const onClose = renderDialog()
    await screen.findByRole('option', { name: /Kiểm tra Unit 3/ })
    const dialog = screen.getByRole('dialog', { name: 'Giao bài kiểm tra' })
    expect(dialog).toContainElement(document.activeElement as HTMLElement)

    screen.getByRole('button', { name: 'Đóng' }).focus()
    await userEvent.selectOptions(screen.getByLabelText('Bài kiểm tra'), 'test-unit3')
    screen.getByRole('button', { name: 'Giao bài' }).focus()
    await userEvent.tab()
    expect(screen.getByLabelText('Bài kiểm tra')).toHaveFocus()
    await userEvent.tab({ shift: true })
    expect(screen.getByRole('button', { name: 'Giao bài' })).toHaveFocus()

    await userEvent.keyboard('{Escape}')
    expect(onClose).toHaveBeenCalled()
  })

  it('không có bài phù hợp thì hướng dẫn xuất bản bài trước', async () => {
    server.use(http.get('*/api/v1/tests', () => HttpResponse.json([TESTS[2]])))
    renderDialog()
    expect(await screen.findByText(/Chưa có bài đã xuất bản/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Giao bài' })).toBeDisabled()
  })
})
