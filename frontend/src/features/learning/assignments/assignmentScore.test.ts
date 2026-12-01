import { describe, expect, it } from 'vitest'
import { formatAssignmentScore, parseAssignmentScore } from './assignmentScore'

describe('parseAssignmentScore (TCH-001)', () => {
  it.each([
    ['0', 0],
    ['8', 8],
    ['8.5', 8.5],
    ['8,5', 8.5],
    ['6.50', 6.5],
    ['10', 10],
  ])('chấp nhận %s', (raw, expected) => {
    expect(parseAssignmentScore(raw)).toBe(expected)
  })

  it.each(['', '8.3', '8.25', '10.5', '11', '-0.5', 'abc', '1e1'])('từ chối "%s"', (raw) => {
    expect(parseAssignmentScore(raw)).toBeNull()
  })
})

describe('formatAssignmentScore', () => {
  it('dùng dấu phẩy thập phân, bỏ ,0', () => {
    expect(formatAssignmentScore(8.5)).toBe('8,5')
    expect(formatAssignmentScore(8)).toBe('8')
    expect(formatAssignmentScore(0)).toBe('0')
    expect(formatAssignmentScore(10)).toBe('10')
  })
})
