import { afterEach, describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import ChangeStudentTeacherDialog from './ChangeStudentTeacherDialog'

const teachers = [
  { id: 't-1', fullName: 'Cô Lan', email: 'lan@test.local', role: 'TEACHER', status: 'ACTIVE' },
  { id: 't-2', fullName: 'Thầy Minh', email: 'minh@test.local', role: 'TEACHER', status: 'ACTIVE' },
]

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function mockApi() {
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
    if (init?.method === 'PUT') {
      return json({ studentId: 'stu-1', teacherId: 't-2', enrollments: [] })
    }
    return String(input).includes('/users') ? json(teachers) : json([])
  })
}

function renderDialog(currentTeacherId: string | null, onClose = vi.fn()) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ChangeStudentTeacherDialog
        studentId="stu-1"
        currentTeacherId={currentTeacherId}
        onClose={onClose}
      />
    </QueryClientProvider>,
  )
  return onClose
}

afterEach(() => vi.restoreAllMocks())

describe('ChangeStudentTeacherDialog (FR-S32)', () => {
  it('đổi giáo viên theo học viên kèm lý do, không cho chọn lại giáo viên hiện tại', async () => {
    const fetchSpy = mockApi()
    const onClose = renderDialog('t-1')

    await screen.findByRole('option', { name: /Thầy Minh/ })
    expect(screen.queryByRole('option', { name: /Cô Lan/ })).not.toBeInTheDocument()
    expect(screen.getByText(/không trừ buổi/)).toBeInTheDocument()

    await userEvent.selectOptions(screen.getByLabelText('Giáo viên mới'), 't-2')
    const submit = screen.getByRole('button', { name: 'Xác nhận' })
    expect(submit).toBeDisabled()
    await userEvent.type(screen.getByLabelText('Lý do đổi giáo viên'), 'Giáo viên bận dài hạn')
    await userEvent.click(submit)

    await vi.waitFor(() => expect(onClose).toHaveBeenCalled())
    const [url, init] = fetchSpy.mock.calls.find(([, i]) => i?.method === 'PUT')!
    expect(String(url)).toContain('/students/stu-1/teacher')
    expect(JSON.parse(String(init?.body))).toEqual({
      teacherId: 't-2',
      reason: 'Giáo viên bận dài hạn',
    })
  })

  it('lần phân công đầu không hỏi lý do', async () => {
    const fetchSpy = mockApi()
    const onClose = renderDialog(null)

    expect(
      screen.getByRole('heading', { name: 'Phân công giáo viên phụ trách' }),
    ).toBeInTheDocument()
    expect(screen.queryByLabelText('Lý do đổi giáo viên')).not.toBeInTheDocument()
    await screen.findByRole('option', { name: /Cô Lan/ })
    await userEvent.selectOptions(screen.getByLabelText('Giáo viên mới'), 't-1')
    await userEvent.click(screen.getByRole('button', { name: 'Xác nhận' }))

    await vi.waitFor(() => expect(onClose).toHaveBeenCalled())
    const [, init] = fetchSpy.mock.calls.find(([, i]) => i?.method === 'PUT')!
    expect(JSON.parse(String(init?.body))).toEqual({ teacherId: 't-1' })
  })
})
