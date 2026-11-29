import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import RegisterSentPage from './RegisterSentPage'

describe('RegisterSentPage (002 US1/AC4)', () => {
  it('có link Quên mật khẩu? cho người đã có tài khoản với email này', () => {
    render(
      <MemoryRouter initialEntries={[{ pathname: '/register/sent', state: { email: 'a@b.vn' } }]}>
        <RegisterSentPage />
      </MemoryRouter>,
    )
    expect(screen.getByRole('link', { name: 'Quên mật khẩu?' })).toHaveAttribute(
      'href',
      '/forgot-password',
    )
    expect(screen.getByRole('link', { name: 'Quay lại đăng nhập' })).toHaveAttribute(
      'href',
      '/login',
    )
  })
})
