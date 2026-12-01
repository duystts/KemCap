import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router'
import CreateUserDialog from './CreateUserDialog'

let created: Record<string, unknown>[] = []

const server = setupServer(
  http.post('*/api/v1/users', async ({ request }) => {
    const body = (await request.json()) as Record<string, unknown>
    created.push(body)
    return HttpResponse.json({ id: 'u-1', ...body, status: 'INVITED' }, { status: 201 })
  }),
)

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
afterEach(() => {
  cleanup()
  server.resetHandlers()
  created = []
})
afterAll(() => server.close())

function renderDialog() {
  const client = new QueryClient({ defaultOptions: { mutations: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <CreateUserDialog open onClose={() => {}} />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

async function fillTeacher(phone: string) {
  const user = userEvent.setup()
  await user.selectOptions(screen.getByRole('combobox'), 'TEACHER')
  await user.type(screen.getByPlaceholderText('Ví dụ: Nguyễn Văn An'), 'Giáo viên A')
  await user.type(screen.getByPlaceholderText('an.nguyen@example.com'), 'gv@test.local')
  if (phone) await user.type(screen.getByLabelText('Số điện thoại'), phone)
  return user
}

describe('CreateUserDialog — số điện thoại (ADM-002)', () => {
  it('chữ cái: báo lỗi ngay dưới ô khi rời ô và không gửi khi bấm tạo', async () => {
    renderDialog()
    const user = await fillTeacher('abc-invalid-phone')
    await user.tab()
    expect(
      screen.getByText('Số điện thoại gồm 10 chữ số bắt đầu bằng 0, hoặc +84 kèm 9 chữ số.'),
    ).toBeInTheDocument()
    expect(screen.getByLabelText('Số điện thoại')).toHaveAttribute('aria-invalid', 'true')

    await user.click(screen.getByRole('button', { name: 'Tạo người dùng' }))
    expect(created).toHaveLength(0)
  })

  it('11 chữ số bị từ chối', async () => {
    renderDialog()
    const user = await fillTeacher('09123456789')
    await user.click(screen.getByRole('button', { name: 'Tạo người dùng' }))
    expect(screen.getByLabelText('Số điện thoại')).toHaveAttribute('aria-invalid', 'true')
    expect(created).toHaveLength(0)
  })

  it('số hợp lệ có dấu cách được gửi dạng liền; bỏ trống thì không gửi phone', async () => {
    renderDialog()
    const user = await fillTeacher('0912 345 678')
    await user.click(screen.getByRole('button', { name: 'Tạo người dùng' }))
    await waitFor(() => expect(created).toHaveLength(1))
    expect(created[0].phone).toBe('0912345678')

    cleanup()
    renderDialog()
    const user2 = await fillTeacher('')
    await user2.click(screen.getByRole('button', { name: 'Tạo người dùng' }))
    await waitFor(() => expect(created).toHaveLength(2))
    expect(created[1]).not.toHaveProperty('phone')
  })
})
