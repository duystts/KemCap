import { afterEach, describe, expect, it, vi } from 'vitest'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import PackageFormDialog from './PackageFormDialog'

function json(status: number, body: unknown) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

describe('PackageFormDialog: tạo gói kèm mở bán (review U7 F8)', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('một lần POST mang cờ mở bán, không gọi PUT sau đó', async () => {
    const calls: { method: string; url: string; body: unknown }[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input)
      const method = init?.method ?? 'GET'
      if (url.endsWith('/courses')) {
        return json(200, [{ id: 'course-1', name: 'IELTS', status: 'ACTIVE' }])
      }
      calls.push({ method, url, body: init?.body ? JSON.parse(String(init.body)) : null })
      return json(201, { id: 'pkg-1', status: 'ACTIVE', openForSelfEnrollment: true })
    })
    const onClose = vi.fn()
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <PackageFormDialog open defaultCourseId="course-1" onClose={onClose} />
      </QueryClientProvider>,
    )
    const user = userEvent.setup()
    await screen.findByRole('option', { name: 'IELTS' })
    await user.type(screen.getByPlaceholderText(/Gói 10 buổi/), 'Gói 8 buổi')
    await user.click(screen.getByLabelText(/Mở bán cho tự đăng ký/))
    await user.click(screen.getByRole('button', { name: 'Tạo gói học' }))

    await waitFor(() => expect(onClose).toHaveBeenCalled())
    expect(calls).toHaveLength(1)
    expect(calls[0].method).toBe('POST')
    expect(calls[0].body).toMatchObject({
      courseId: 'course-1',
      name: 'Gói 8 buổi',
      openForSelfEnrollment: true,
      discountTiers: [],
    })
  })

  it('thêm bậc giảm giá nhiều tháng bằng nút gợi ý, xem trước giá và gửi discountTiers khi tạo/sửa', async () => {
    const calls: { method: string; url: string; body: unknown }[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input)
      const method = init?.method ?? 'GET'
      if (url.endsWith('/courses')) {
        return json(200, [{ id: 'course-1', name: 'IELTS', status: 'ACTIVE' }])
      }
      calls.push({ method, url, body: init?.body ? JSON.parse(String(init.body)) : null })
      return json(201, { id: 'pkg-1', status: 'ACTIVE', openForSelfEnrollment: false })
    })
    const onClose = vi.fn()
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <PackageFormDialog open defaultCourseId="course-1" onClose={onClose} />
      </QueryClientProvider>,
    )
    const user = userEvent.setup()
    await screen.findByRole('option', { name: 'IELTS' })
    await user.type(screen.getByPlaceholderText(/Gói 10 buổi/), 'Gói IELTS chuẩn')
    await user.click(screen.getByRole('button', { name: '+ 3 tháng (-10%)' }))

    // 10 buổi * 3 = 30 buổi, 60 ngày * 3 = 180 ngày, 4.500.000 * 3 * 0.9 = 12.150.000 đ
    expect(screen.getByText(/30 buổi · 180 ngày/)).toBeInTheDocument()
    expect(screen.getByText('12.150.000 đ')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Tạo gói học' }))
    await waitFor(() => expect(onClose).toHaveBeenCalled())
    expect(calls[0].body).toMatchObject({
      name: 'Gói IELTS chuẩn',
      discountTiers: [{ months: 3, discountPercent: 10 }],
    })
  })
})
