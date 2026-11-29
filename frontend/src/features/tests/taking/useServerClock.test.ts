import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { act, renderHook } from '@testing-library/react'
import { formatRemaining, useServerClock } from './useServerClock'

// NFR-REL-02: đồng hồ người làm theo serverNow, không theo đồng hồ máy.
const SERVER_NOW = Date.parse('2026-11-25T03:00:00Z')
const DEADLINE = new Date(SERVER_NOW + 30 * 60_000).toISOString()
const TEN_MIN = 10 * 60_000

beforeEach(() => vi.useFakeTimers())
afterEach(() => vi.useRealTimers())

describe('useServerClock (NFR-REL-02)', () => {
  it.each([
    ['máy nhanh 10 phút', TEN_MIN],
    ['máy chậm 10 phút', -TEN_MIN],
    ['máy đúng giờ', 0],
  ])('%s: thời gian còn lại lệch ≤ 2 s', (_name, skew) => {
    vi.setSystemTime(SERVER_NOW + skew)
    const { result } = renderHook(() =>
      useServerClock({ serverNow: new Date(SERVER_NOW).toISOString(), deadlineAt: DEADLINE }),
    )
    expect(Math.abs((result.current.remainingMs ?? 0) - 30 * 60_000)).toBeLessThanOrEqual(2000)

    act(() => vi.advanceTimersByTime(60_000))
    expect(Math.abs((result.current.remainingMs ?? 0) - 29 * 60_000)).toBeLessThanOrEqual(2000)
  })

  it('về 0 thì gọi callback hết giờ đúng một lần', () => {
    vi.setSystemTime(SERVER_NOW - TEN_MIN)
    const onExpire = vi.fn()
    const deadline = new Date(SERVER_NOW + 5_000).toISOString()
    const { result } = renderHook(() =>
      useServerClock({
        serverNow: new Date(SERVER_NOW).toISOString(),
        deadlineAt: deadline,
        onExpire,
      }),
    )
    act(() => vi.advanceTimersByTime(4_000))
    expect(onExpire).not.toHaveBeenCalled()
    act(() => vi.advanceTimersByTime(2_000))
    expect(onExpire).toHaveBeenCalledTimes(1)
    expect(result.current.remainingMs).toBe(0)
    act(() => vi.advanceTimersByTime(5_000))
    expect(onExpire).toHaveBeenCalledTimes(1)
  })

  it('bài không giới hạn thời gian thì không đếm ngược', () => {
    const onExpire = vi.fn()
    const { result } = renderHook(() =>
      useServerClock({ serverNow: new Date().toISOString(), deadlineAt: null, onExpire }),
    )
    act(() => vi.advanceTimersByTime(60_000))
    expect(result.current.remainingMs).toBeNull()
    expect(onExpire).not.toHaveBeenCalled()
  })

  it('định dạng mm:ss và h:mm:ss', () => {
    expect(formatRemaining(0)).toBe('00:00')
    expect(formatRemaining(65_400)).toBe('01:06')
    expect(formatRemaining(3_725_000)).toBe('1:02:05')
  })
})
