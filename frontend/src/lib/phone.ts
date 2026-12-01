/**
 * Số điện thoại Việt Nam (BUG-ADM-002), khớp `PhoneFormat` ở backend: 10 chữ số bắt đầu bằng 0,
 * hoặc +84 kèm 9 chữ số.
 */
export const PHONE_PATTERN = /^(0|\+84)[0-9]{9}$/

export const PHONE_ERROR = 'Số điện thoại gồm 10 chữ số bắt đầu bằng 0, hoặc +84 kèm 9 chữ số.'

/** Cho phép gõ kèm dấu cách, chấm, gạch để dễ đọc; gửi lên dạng liền. */
export function normalizePhone(value: string): string {
  return value.replace(/[\s.-]/g, '')
}

/** Thông điệp lỗi, hoặc null nếu hợp lệ. Bỏ trống được vì số điện thoại là tùy chọn. */
export function phoneError(value: string): string | null {
  const normalized = normalizePhone(value)
  return normalized === '' || PHONE_PATTERN.test(normalized) ? null : PHONE_ERROR
}
