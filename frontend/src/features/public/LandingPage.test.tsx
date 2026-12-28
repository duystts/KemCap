import { afterEach, describe, expect, it, vi } from 'vitest'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router'
import LandingPage from './LandingPage'

const auth = vi.hoisted(() => ({
  status: 'anonymous' as 'anonymous' | 'authenticated',
  me: null as null | { id: string; role: 'ADMIN' | 'TEACHER' | 'STUDENT'; fullName: string },
}))

vi.mock('@/app/AuthProvider', () => ({
  useAuth: () => auth,
}))

vi.mock('@/app/ThemeSelect', () => ({
  ThemeSelect: () => null,
}))

const samplePayload = {
  courses: [
    {
      id: 'c-1',
      name: 'IELTS 1-1',
      description: 'Luyện thi cá nhân hóa 4 kỹ năng',
    },
  ],
  offerings: [
    {
      packageId: 'pkg-1',
      courseId: 'c-1',
      courseName: 'IELTS 1-1',
      packageName: 'Gói 12 buổi',
      sessions: 12,
      sessionMinutes: 60,
      validityDays: 90,
      priceVnd: 4000000,
      discountTiers: [
        {
          months: 3,
          discountPercent: 10,
          sessions: 36,
          validityDays: 270,
          listPriceVnd: 12000000,
          finalPriceVnd: 10800000,
        },
      ],
    },
  ],
}

function renderPage() {
  vi.spyOn(globalThis, 'fetch').mockImplementation(
    async () =>
      new Response(JSON.stringify(samplePayload), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
  )
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <LandingPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('LandingPage', () => {
  afterEach(() => {
    vi.restoreAllMocks()
    auth.status = 'anonymous'
    auth.me = null
  })

  it('hiển thị khóa học, gói mở bán công khai và đổi giá khi chọn kỳ hạn ưu đãi', async () => {
    renderPage()

    expect(await screen.findByText('Luyện thi cá nhân hóa 4 kỹ năng')).toBeInTheDocument()
    const list = screen.getByRole('list', { name: 'Gói học mở bán' })
    expect(within(list).getByText('4.000.000 đ')).toBeInTheDocument()

    await userEvent.click(within(list).getByRole('button', { name: /3 tháng \(-10%\)/ }))
    expect(within(list).getByText('10.800.000 đ')).toBeInTheDocument()
    expect(within(list).getByText('36 buổi')).toBeInTheDocument()

    expect(screen.getByRole('link', { name: 'Đăng ký & Làm test thử miễn phí' })).toHaveAttribute(
      'href',
      '/register',
    )
    expect(screen.getAllByRole('link', { name: 'Đăng nhập' })[0]).toHaveAttribute('href', '/login')
  })

  it('người dùng đã đăng nhập thấy nút vào trang chủ theo vai trò', async () => {
    auth.status = 'authenticated'
    auth.me = { id: 'adm-1', role: 'ADMIN', fullName: 'Giáo vụ' }
    renderPage()

    expect(await screen.findByRole('link', { name: 'Vào trang của tôi' })).toHaveAttribute(
      'href',
      '/admin',
    )
    expect(screen.getByRole('link', { name: 'Vào bảng điều khiển' })).toHaveAttribute(
      'href',
      '/admin',
    )
  })
})
