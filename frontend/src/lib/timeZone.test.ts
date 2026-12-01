import { describe, expect, it } from 'vitest'
import { utcOffsetLabel } from './timeZone'

describe('utcOffsetLabel (TCH-002)', () => {
  it('Việt Nam là GMT+7', () => {
    expect(utcOffsetLabel('Asia/Ho_Chi_Minh', new Date('2026-12-01T00:00:00Z'))).toBe('GMT+7')
  })

  it('tính theo giờ mùa hè của múi giờ có đổi giờ', () => {
    expect(utcOffsetLabel('Europe/London', new Date('2026-07-01T00:00:00Z'))).toBe('GMT+1')
    expect(utcOffsetLabel('Europe/London', new Date('2026-12-01T00:00:00Z'))).toBe('GMT')
  })

  it('múi giờ không hợp lệ thì trả lại nguyên tên', () => {
    expect(utcOffsetLabel('Not/AZone')).toBe('Not/AZone')
  })
})
