import { describe, expect, it } from 'vitest'
import { loginPath, safeRedirect } from './loginRedirect'

describe('loginRedirect (PUB-004)', () => {
  it('ghi đích quay lại vào query redirect', () => {
    expect(loginPath('/sessions/abc/classroom')).toBe(
      '/login?redirect=%2Fsessions%2Fabc%2Fclassroom',
    )
  })

  it('nhận đường dẫn nội bộ', () => {
    expect(safeRedirect('/sessions/abc/classroom')).toBe('/sessions/abc/classroom')
    expect(safeRedirect('/admin/users?status=ACTIVE')).toBe('/admin/users?status=ACTIVE')
  })

  it.each([null, undefined, '', 'https://evil.example', '//evil.example', '/\\evil.example'])(
    'bỏ đích ngoài hoặc rỗng: %s',
    (value) => {
      expect(safeRedirect(value)).toBeNull()
    },
  )

  it('không quay lại chính trang đăng nhập', () => {
    expect(safeRedirect('/login')).toBeNull()
    expect(safeRedirect('/login?redirect=%2Fx')).toBeNull()
  })
})
