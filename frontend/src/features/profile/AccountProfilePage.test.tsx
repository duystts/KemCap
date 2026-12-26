import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { toast } from 'sonner'
import AccountProfilePage from './AccountProfilePage'

const reloadMe = vi.hoisted(() => vi.fn().mockResolvedValue(undefined))
const mockMe = vi.hoisted(() => ({
  id: 'u-1',
  email: 'an@test.local',
  fullName: 'An Nguyễn',
  phone: '0901234567',
  role: 'STUDENT' as const,
  status: 'ACTIVE' as const,
  timezone: 'Asia/Ho_Chi_Minh',
  consentRequired: false,
  currentPolicyVersion: '2026-11',
}))

vi.mock('@/app/AuthProvider', () => ({
  useAuth: () => ({
    me: mockMe,
    reloadMe,
  }),
}))

function json(status: number, body?: unknown) {
  return new Response(body === undefined ? null : JSON.stringify(body), {
    status,
    headers: body === undefined ? undefined : { 'Content-Type': 'application/json' },
  })
}

function renderPage() {
  return render(
    <MemoryRouter>
      <AccountProfilePage />
    </MemoryRouter>,
  )
}

describe('AccountProfilePage', () => {
  beforeEach(() => {
    reloadMe.mockClear()
    vi.spyOn(toast, 'success').mockImplementation(() => '')
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('cập nhật họ tên, số điện thoại và múi giờ qua PATCH /me và gọi reloadMe', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      if (String(input).endsWith('/me') && init?.method === 'PATCH') {
        return json(200, { ...mockMe, ...JSON.parse(String(init.body)) })
      }
      return json(404)
    })

    renderPage()
    const nameInput = screen.getByLabelText('Họ và tên')
    await userEvent.clear(nameInput)
    await userEvent.type(nameInput, 'Nguyễn Minh An')
    const tzSelect = screen.getByLabelText('Múi giờ hiển thị')
    await userEvent.selectOptions(tzSelect, 'Asia/Tokyo')
    await userEvent.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))

    await waitFor(() => expect(reloadMe).toHaveBeenCalledTimes(1))
    const patchCall = fetchMock.mock.calls.find(
      ([url, init]) => String(url).endsWith('/me') && init?.method === 'PATCH',
    )
    expect(JSON.parse(String(patchCall?.[1]?.body))).toEqual({
      fullName: 'Nguyễn Minh An',
      phone: '0901234567',
      timezone: 'Asia/Tokyo',
    })
    expect(toast.success).toHaveBeenCalledWith('Đã cập nhật thông tin tài khoản.')
  })

  it('chặn số điện thoại sai định dạng ngay trên form', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch')
    renderPage()

    const phoneInput = screen.getByLabelText('Số điện thoại (tùy chọn)')
    await userEvent.clear(phoneInput)
    await userEvent.type(phoneInput, '12345')
    await userEvent.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))

    expect(
      await screen.findByText('Số điện thoại gồm 10 chữ số bắt đầu bằng 0, hoặc +84 kèm 9 chữ số.'),
    ).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('đổi mật khẩu thành công qua POST /me/change-password', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      if (String(input).endsWith('/me/change-password') && init?.method === 'POST') {
        return json(204)
      }
      return json(404)
    })

    renderPage()
    await userEvent.type(screen.getByLabelText('Mật khẩu hiện tại'), 'MatKhauCu1')
    await userEvent.type(screen.getByLabelText('Mật khẩu mới'), 'MatKhauMoi9')
    await userEvent.type(screen.getByLabelText('Nhập lại mật khẩu mới'), 'MatKhauMoi9')
    await userEvent.click(screen.getByRole('button', { name: 'Đổi mật khẩu' }))

    await waitFor(() => expect(toast.success).toHaveBeenCalledWith('Đã đổi mật khẩu thành công.'))
    const call = fetchMock.mock.calls.find(([url]) => String(url).endsWith('/me/change-password'))
    expect(JSON.parse(String(call?.[1]?.body))).toEqual({
      currentPassword: 'MatKhauCu1',
      newPassword: 'MatKhauMoi9',
    })
  })

  it('báo lỗi khi mật khẩu nhập lại không khớp và khi server trả lỗi currentPassword', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async () =>
      json(400, {
        status: 400,
        code: 'VALIDATION_FAILED',
        detail: 'Dữ liệu không hợp lệ',
        errors: [{ field: 'currentPassword', message: 'Mật khẩu hiện tại không đúng' }],
      }),
    )

    renderPage()
    await userEvent.type(screen.getByLabelText('Mật khẩu hiện tại'), 'SaiMatKhau1')
    await userEvent.type(screen.getByLabelText('Mật khẩu mới'), 'MatKhauMoi9')
    await userEvent.type(screen.getByLabelText('Nhập lại mật khẩu mới'), 'KhacNhau99')
    await userEvent.click(screen.getByRole('button', { name: 'Đổi mật khẩu' }))
    expect(await screen.findByText('Mật khẩu nhập lại không khớp')).toBeInTheDocument()

    const confirm = screen.getByLabelText('Nhập lại mật khẩu mới')
    await userEvent.clear(confirm)
    await userEvent.type(confirm, 'MatKhauMoi9')
    await userEvent.click(screen.getByRole('button', { name: 'Đổi mật khẩu' }))
    expect(await screen.findByText('Mật khẩu hiện tại không đúng')).toBeInTheDocument()
  }, 15_000)
})
