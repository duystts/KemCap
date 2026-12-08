import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes } from 'react-router'
import { setAccessToken } from '@/lib/api/client'
import {
  getMockAttempt,
  resetTestsTakingMock,
  testsTakingHandlers,
} from '@/mocks/handlers/tests-taking'
import GradeAttemptPage from './GradeAttemptPage'
import GradingQueuePage from './GradingQueuePage'

const ADMIN = { id: 'user-admin-1', role: 'ADMIN', timezone: 'Asia/Ho_Chi_Minh' }
const auth = vi.hoisted(() => ({
  me: { id: 'user-admin-1', role: 'ADMIN', timezone: 'Asia/Ho_Chi_Minh' } as {
    id: string
    role: string
    timezone: string
  },
}))
vi.mock('@/app/AuthProvider', () => ({ useAuth: () => auth }))

// FR-S18, S-US3.6, S-US3.7.
const server = setupServer(
  ...testsTakingHandlers,
  http.get('*/api/v1/users', () =>
    HttpResponse.json([
      { id: 'user-teacher-1', fullName: 'Nguyễn Thị Lan', role: 'TEACHER', status: 'ACTIVE' },
      { id: 'user-teacher-2', fullName: 'Trần Văn Minh', role: 'TEACHER', status: 'ACTIVE' },
    ]),
  ),
)

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
beforeEach(() => {
  resetTestsTakingMock()
  auth.me = ADMIN
  setAccessToken('mock-token-user-admin-1')
})
afterEach(() => {
  cleanup()
  server.resetHandlers()
})
afterAll(() => {
  setAccessToken(null)
  server.close()
})

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/admin/grading" element={<GradingQueuePage />} />
          <Route path="/admin/grading/:attemptId" element={<GradeAttemptPage />} />
          <Route path="/teacher/grading/:attemptId" element={<GradeAttemptPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('GradeAttemptPage (S-US3.6)', () => {
  it('hiện hướng dẫn chấm, số từ và cờ báo lỗi âm thanh', async () => {
    renderAt('/admin/grading/att-graded-1')
    expect(await screen.findByRole('heading', { name: /Lê Thu Hà/ })).toBeInTheDocument()
    expect(screen.getByText(/Người làm đã báo lỗi âm thanh/)).toBeInTheDocument()
    const essay = screen.getByRole('region', { name: 'Câu tự luận 1' })
    expect(within(essay).getByText(/Đủ 3 ý/)).toBeInTheDocument()
    expect(within(essay).getByText('21/50 từ')).toBeInTheDocument()
    expect(within(essay).getByText(/I get up at six/)).toBeInTheDocument()
  })

  it('điểm ngoài 0..điểm câu bị chặn ở form, không gửi', async () => {
    const user = userEvent.setup()
    renderAt('/admin/grading/att-graded-1')
    const points = await screen.findByLabelText('Điểm (0–5)')
    await user.type(points, '6')
    await user.click(screen.getByRole('button', { name: 'Lưu điểm' }))
    expect(screen.getByText('Điểm phải từ 0 đến 5.')).toBeInTheDocument()
    expect(points).toHaveAttribute('aria-invalid', 'true')
    expect(getMockAttempt('att-graded-1')?.grades).toEqual({})
  })

  it('422 POINTS_OUT_OF_RANGE hiện thông điệp', async () => {
    const user = userEvent.setup()
    server.use(
      http.put('*/api/v1/attempts/:id/answers/:questionId/grade', () =>
        HttpResponse.json({ status: 422, code: 'POINTS_OUT_OF_RANGE' }, { status: 422 }),
      ),
    )
    renderAt('/admin/grading/att-graded-1')
    await user.type(await screen.findByLabelText('Điểm (0–5)'), '4')
    await user.click(screen.getByRole('button', { name: 'Lưu điểm' }))
    expect(
      await screen.findByText('Điểm nằm ngoài khoảng cho phép của câu hỏi.'),
    ).toBeInTheDocument()
  })

  it('lưu điểm và nhận xét; chấm xong câu cuối thì lượt hoàn tất', async () => {
    const user = userEvent.setup()
    renderAt('/admin/grading/att-graded-1')
    await user.type(await screen.findByLabelText('Điểm (0–5)'), '3,5')
    await user.type(screen.getByLabelText('Nhận xét'), 'Đủ ý, cần thêm từ nối.')
    await user.click(screen.getByRole('button', { name: 'Lưu điểm' }))
    expect(await screen.findByText('Đã chấm xong lượt làm này.')).toBeInTheDocument()
    expect(getMockAttempt('att-graded-1')?.grades.q10).toEqual({
      points: 3.5,
      comment: 'Đủ ý, cần thêm từ nối.',
    })
    expect(getMockAttempt('att-graded-1')?.status).toBe('COMPLETED')
  })
})

describe('GradeAttemptPage — xem bài làm đầy đủ (review B3b F3)', () => {
  it('giáo vụ thấy kết quả, chẩn đoán và câu trắc nghiệm của học viên, không có đáp án đúng', async () => {
    renderAt('/admin/grading/att-graded-1')
    await screen.findByRole('heading', { name: 'Chấm bài của Lê Thu Hà' })
    const result = screen.getByRole('region', { name: 'Kết quả' })
    expect(within(result).getByRole('table', { name: 'Kết quả theo kỹ năng' })).toBeInTheDocument()
    const diag = within(result).getByRole('region', { name: 'Chẩn đoán' })
    expect(within(diag).getByRole('list', { name: 'Theo loại kiến thức' })).toBeInTheDocument()
    expect(within(diag).getByRole('group', { name: 'Từ vựng' })).toBeInTheDocument()
    const work = screen.getByRole('region', { name: 'Bài làm của học viên' })
    const q1 = within(work).getByRole('radiogroup', { name: /^Câu 1[.]/ })
    expect(within(q1).getByRole('radio', { name: 'at' })).toBeChecked()
    expect(within(q1).getByRole('radio', { name: 'at' })).toBeDisabled()
    // Không lộ đáp án đúng; nhân sự thấy điểm từng câu trắc nghiệm (T249, Clarification 2026-11-29)
    expect(screen.queryByText(/Đáp án đúng/)).toBeNull()
    expect(within(q1).getByText(/Điểm: \d/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Lưu điểm' })).toBeInTheDocument()
  })

  it('giáo viên phụ trách (không được giao chấm): chỉ đọc, không form chấm, không hướng dẫn chấm', async () => {
    auth.me = { id: 'user-teacher-1', role: 'TEACHER', timezone: 'Asia/Ho_Chi_Minh' }
    setAccessToken('mock-token-user-teacher-1')
    renderAt('/teacher/grading/att-graded-1')
    expect(
      await screen.findByRole('heading', { name: 'Bài làm của Lê Thu Hà' }),
    ).toBeInTheDocument()
    expect(screen.getByText(/chế độ chỉ đọc/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Lưu điểm' })).toBeNull()
    expect(screen.queryByLabelText(/Điểm \(0/)).toBeNull()
    expect(screen.queryByText(/Hướng dẫn chấm/)).toBeNull()
    expect(screen.queryByText(/Đủ 3 ý/)).toBeNull()
    expect(screen.getByRole('region', { name: 'Chẩn đoán' })).toBeInTheDocument()
    expect(screen.getByText(/I get up at six/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Về hồ sơ học viên' })).toHaveAttribute(
      'href',
      '/teacher/students/user-student-under16',
    )
  })

  it('giáo viên được giao chấm thấy form chấm và hướng dẫn chấm', async () => {
    getMockAttempt('att-graded-1')!.graderId = 'user-teacher-2'
    auth.me = { id: 'user-teacher-2', role: 'TEACHER', timezone: 'Asia/Ho_Chi_Minh' }
    setAccessToken('mock-token-user-teacher-2')
    renderAt('/teacher/grading/att-graded-1')
    expect(
      await screen.findByRole('heading', { name: 'Chấm bài của Lê Thu Hà' }),
    ).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Lưu điểm' })).toBeInTheDocument()
    expect(screen.getByText(/Đủ 3 ý/)).toBeInTheDocument()
  })
})

describe('GradingQueuePage (S-US3.6, S-US3.7)', () => {
  it('giáo vụ thấy lượt chờ chấm kèm cờ lỗi âm thanh và giao giáo viên chấm', async () => {
    const user = userEvent.setup()
    renderAt('/admin/grading')
    const row = await screen.findByRole('row', { name: /Lê Thu Hà/ })
    expect(row).toHaveTextContent('Báo lỗi âm thanh')
    expect(within(row).getByRole('link', { name: 'Chấm' })).toHaveAttribute(
      'href',
      '/admin/grading/att-graded-1',
    )
    await user.selectOptions(
      within(row).getByRole('combobox', { name: 'Giáo viên chấm' }),
      'user-teacher-2',
    )
    await user.click(within(row).getByRole('button', { name: 'Giao chấm' }))
    expect(await within(row).findByText('Người chấm: Trần Văn Minh')).toBeInTheDocument()
    expect(getMockAttempt('att-graded-1')?.graderId).toBe('user-teacher-2')
  })
})
