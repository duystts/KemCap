import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { MemoryRouter } from 'react-router'
import ForgotPasswordPage from './ForgotPasswordPage'

const server = setupServer()

beforeAll(() => server.listen())
afterEach(() => server.resetHandlers())
afterAll(() => server.close())

function renderPage() {
  return render(
    <MemoryRouter>
      <ForgotPasswordPage />
    </MemoryRouter>,
  )
}

describe('ForgotPasswordPage — giới hạn tần suất (002 NFR-SEC-05, UX-03)', () => {
  it('429 RATE_LIMITED hiện thông điệp tiếng Việt kèm số phút và nút gửi dùng lại được', async () => {
    server.use(
      http.post('*/api/v1/auth/forgot-password', () =>
        HttpResponse.json(
          {
            status: 429,
            code: 'RATE_LIMITED',
            detail: 'Bạn thao tác quá nhiều lần, vui lòng thử lại sau',
          },
          { status: 429, headers: { 'Retry-After': '120' } },
        ),
      ),
    )
    const user = userEvent.setup()
    renderPage()

    await user.type(screen.getByLabelText('Email'), 'hv@test.local')
    await user.click(screen.getByRole('button', { name: 'Gửi link đặt lại' }))

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('Bạn thao tác quá nhiều lần')
    expect(alert).toHaveTextContent('2 phút')
    expect(screen.getByRole('button', { name: 'Gửi link đặt lại' })).toBeEnabled()
  })

  it('202 hiện thông báo đã gửi như cũ', async () => {
    server.use(
      http.post('*/api/v1/auth/forgot-password', () => new HttpResponse(null, { status: 202 })),
    )
    const user = userEvent.setup()
    renderPage()

    await user.type(screen.getByLabelText('Email'), 'hv@test.local')
    await user.click(screen.getByRole('button', { name: 'Gửi link đặt lại' }))

    expect(await screen.findByText(/Nếu email tồn tại trong hệ thống/)).toBeInTheDocument()
  })

  it('PUB-003: rời ô email khi sai định dạng thì báo ngay, sửa đúng thì hết báo', async () => {
    const user = userEvent.setup()
    renderPage()
    const email = screen.getByLabelText('Email')

    await user.type(email, 'not-an-email')
    await user.tab()

    expect(
      await screen.findByText('Email không hợp lệ (ví dụ: ten@domain.com)'),
    ).toBeInTheDocument()
    expect(email).toHaveAttribute('aria-invalid', 'true')

    await user.clear(email)
    await user.type(email, 'ten@domain.com')

    expect(screen.queryByText(/Email không hợp lệ/)).not.toBeInTheDocument()
    expect(email).toHaveAttribute('aria-invalid', 'false')
  })
})
