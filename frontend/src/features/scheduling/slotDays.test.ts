import { describe, expect, it } from 'vitest'
import { addDays, startOfZonedDay, zonedDateString, zonedDayRange } from './slotDays'

const VN = 'Asia/Ho_Chi_Minh'

describe('slotDays — chia ngày theo múi giờ người xem', () => {
  it('06:00 sáng giờ VN (23:00Z hôm trước) thuộc ngày VN, không phải ngày UTC', () => {
    const at = new Date('2026-11-30T23:00:00Z')
    expect(zonedDateString(at, VN)).toBe('2026-12-01')
    expect(zonedDateString(at, 'UTC')).toBe('2026-11-30')
  })

  it('khoảng của một ngày VN là 17:00Z hôm trước tới 17:00Z hôm đó', () => {
    expect(zonedDayRange('2026-12-01', VN)).toEqual({
      from: '2026-11-30T17:00:00.000Z',
      to: '2026-12-01T17:00:00.000Z',
    })
  })

  it('múi giờ có giờ mùa hè: ngày đổi giờ dài 23 tiếng', () => {
    const from = startOfZonedDay('2026-03-08', 'America/New_York')
    const to = startOfZonedDay('2026-03-09', 'America/New_York')
    expect(from.toISOString()).toBe('2026-03-08T05:00:00.000Z')
    expect(to.toISOString()).toBe('2026-03-09T04:00:00.000Z')
  })

  it('cộng ngày qua tháng và năm', () => {
    expect(addDays('2026-12-31', 1)).toBe('2027-01-01')
    expect(addDays('2026-02-28', 1)).toBe('2026-03-01')
  })
})
