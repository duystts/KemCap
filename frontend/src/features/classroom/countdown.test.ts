import { describe, expect, it } from 'vitest'
import { formatCountdown, roomOpensAt } from './countdown'

const MIN = 60_000
const HOUR = 60 * MIN

describe('phòng chờ (CRS-002)', () => {
  it('phòng mở trước giờ học 10 phút', () => {
    expect(roomOpensAt('2026-12-02T08:00:00Z')).toBe(Date.parse('2026-12-02T07:50:00Z'))
  })

  it.each([
    [2 * HOUR + 15 * MIN, '02 giờ 15 phút'],
    [5 * MIN + 30_000, '05 phút 30 giây'],
    [26 * HOUR + 20 * MIN, '1 ngày 02 giờ 20 phút'],
    [500, '00 phút 01 giây'],
  ])('%i ms → %s', (ms, text) => {
    expect(formatCountdown(ms)).toBe(text)
  })

  it('hết giờ thì rỗng', () => {
    expect(formatCountdown(0)).toBe('')
    expect(formatCountdown(-1000)).toBe('')
  })
})
