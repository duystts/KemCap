import { afterEach, describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import { setAccessToken } from '@/lib/api/client'
import { AuthProvider, useAuth } from './AuthProvider'

function Status() {
  return <p>{useAuth().status}</p>
}

describe('AuthProvider — khôi phục phiên lúc tải trang (PUB-001)', () => {
  afterEach(() => {
    vi.restoreAllMocks()
    setAccessToken(null)
  })

  it('chưa từng đăng nhập trên trình duyệt: không gọi /auth/refresh, là khách ngay', () => {
    localStorage.removeItem('ep.hasSession')
    const fetchMock = vi.spyOn(globalThis, 'fetch')

    render(
      <AuthProvider>
        <Status />
      </AuthProvider>,
    )

    expect(screen.getByText('anonymous')).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('có dấu phiên: thử refresh; cookie hết hạn thì thành khách và xóa dấu', async () => {
    localStorage.setItem('ep.hasSession', '1')
    const fetchMock = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValue(new Response(JSON.stringify({ code: 'UNAUTHENTICATED' }), { status: 401 }))

    render(
      <AuthProvider>
        <Status />
      </AuthProvider>,
    )

    expect(screen.getByText('loading')).toBeInTheDocument()
    expect(await screen.findByText('anonymous')).toBeInTheDocument()
    expect(String(fetchMock.mock.calls[0][0])).toMatch(/\/auth\/refresh$/)
    expect(localStorage.getItem('ep.hasSession')).toBeNull()
  })
})
