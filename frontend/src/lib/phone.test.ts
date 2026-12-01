import { describe, expect, it } from 'vitest'
import { normalizePhone, PHONE_ERROR, phoneError } from './phone'

describe('phoneError (ADM-002)', () => {
  it.each(['0912345678', '+84912345678', '0912 345 678', '091-234-5678', ''])(
    'chấp nhận %s',
    (value) => {
      expect(phoneError(value)).toBeNull()
    },
  )

  it.each(['abc-invalid-phone', '09123456789', '091234567', '+849123456789', '84912345678'])(
    'từ chối %s',
    (value) => {
      expect(phoneError(value)).toBe(PHONE_ERROR)
    },
  )

  it('bỏ dấu cách, chấm, gạch khi gửi', () => {
    expect(normalizePhone('0912.345 678')).toBe('0912345678')
  })
})
