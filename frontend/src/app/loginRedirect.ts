/**
 * Đường dẫn quay lại sau khi đăng nhập (PUB-004). Giữ trên URL (`/login?redirect=…`) để tải lại trang
 * hoặc mở link trong thẻ mới vẫn quay về đúng chỗ.
 */
export function loginPath(target: string): string {
  return `/login?redirect=${encodeURIComponent(target)}`
}

/**
 * Chỉ nhận đường dẫn nội bộ: bắt đầu bằng một dấu `/`, không phải `//host` hay `/\host` (trình duyệt
 * hiểu là trang ngoài), và không quay lại chính trang đăng nhập.
 */
export function safeRedirect(value: string | null | undefined): string | null {
  if (!value || !value.startsWith('/')) return null
  if (value.startsWith('//') || value.startsWith('/\\')) return null
  if (value === '/login' || value.startsWith('/login?') || value.startsWith('/login/')) return null
  return value
}
