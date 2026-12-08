import { afterEach, describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import CreateEnrollmentDialog from './CreateEnrollmentDialog'

const teachers = [
  { id: 't-1', fullName: 'Cô Lan', email: 'lan@test.local', role: 'TEACHER', status: 'ACTIVE' },
  { id: 't-2', fullName: 'Thầy Minh', email: 'minh@test.local', role: 'TEACHER', status: 'ACTIVE' },
]
const packages = [
  {
    id: 'p-1',
    courseId: 'c-1',
    name: 'Giao tiếp 12 buổi',
    sessionCount: 12,
    sessionMinutes: 45,
    validityDays: 90,
    priceVnd: 3000000,
    status: 'ACTIVE',
  },
]

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

/** Giả lập API: danh sách giáo viên, gói, ghi danh của học viên; ghi lại body POST /enrollments. */
function mockApi(studentEnrollments: unknown[]) {
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
    const url = String(input)
    if (init?.method === 'POST' && url.includes('/enrollments')) {
      return json({ id: 'enr-new' }, 201)
    }
    if (url.includes('/users')) return json(teachers)
    if (url.includes('/packages')) return json(packages)
    if (url.includes('/enrollments')) return json(studentEnrollments)
    return json([])
  })
}

function renderDialog() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <CreateEnrollmentDialog defaultStudentId="stu-1" open onClose={vi.fn()} />
    </QueryClientProvider>,
  )
}

function postedBody(fetchSpy: ReturnType<typeof mockApi>) {
  const call = fetchSpy.mock.calls.find(([, init]) => init?.method === 'POST')
  return JSON.parse(String(call?.[1]?.body))
}

afterEach(() => vi.restoreAllMocks())

describe('CreateEnrollmentDialog: một học viên một giáo viên (FR-S32)', () => {
  it('học viên đã có giáo viên: tự điền và khóa ô giáo viên, gửi đúng giáo viên đó', async () => {
    const fetchSpy = mockApi([
      { id: 'enr-old', studentId: 'stu-1', teacherId: 't-9', status: 'CANCELLED' },
      { id: 'enr-1', studentId: 'stu-1', teacherId: 't-2', status: 'ACTIVE' },
    ])
    renderDialog()

    const select = screen.getByLabelText(/Giáo viên 1 kèm 1 phụ trách/)
    await vi.waitFor(() => expect(select).toHaveValue('t-2'))
    expect(select).toBeDisabled()
    expect(screen.getByText(/dùng nút "Đổi giáo viên" ở trang học viên/)).toBeInTheDocument()

    await screen.findByRole('option', { name: /Giao tiếp 12 buổi/ })
    await userEvent.selectOptions(screen.getByLabelText(/Gói học đăng ký/), 'p-1')
    await userEvent.click(screen.getByRole('button', { name: 'Xác nhận ghi danh' }))

    await vi.waitFor(() => expect(postedBody(fetchSpy)).toMatchObject({ teacherId: 't-2' }))
    expect(postedBody(fetchSpy)).toMatchObject({ studentId: 'stu-1', packageId: 'p-1' })
  })

  it('học viên chưa có giáo viên (chỉ có ghi danh đã hủy): chọn giáo viên tự do', async () => {
    const fetchSpy = mockApi([
      { id: 'enr-old', studentId: 'stu-1', teacherId: 't-9', status: 'CANCELLED' },
    ])
    renderDialog()

    const select = screen.getByLabelText(/Giáo viên 1 kèm 1 phụ trách/)
    await vi.waitFor(() => expect(select).not.toBeDisabled())
    await screen.findByRole('option', { name: /Cô Lan/ })
    expect(select).toHaveValue('')
    expect(screen.queryByText(/dùng nút "Đổi giáo viên"/)).not.toBeInTheDocument()

    await userEvent.selectOptions(select, 't-1')
    await screen.findByRole('option', { name: /Giao tiếp 12 buổi/ })
    await userEvent.selectOptions(screen.getByLabelText(/Gói học đăng ký/), 'p-1')
    await userEvent.click(screen.getByRole('button', { name: 'Xác nhận ghi danh' }))

    await vi.waitFor(() => expect(postedBody(fetchSpy)).toMatchObject({ teacherId: 't-1' }))
  })
})
