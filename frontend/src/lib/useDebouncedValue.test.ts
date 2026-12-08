import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { act, renderHook } from '@testing-library/react'
import { useDebouncedValue } from './useDebouncedValue'

describe('useDebouncedValue (ADM-006)', () => {
  beforeEach(() => {
    vi.useFakeTimers()
  })
  afterEach(() => {
    vi.useRealTimers()
  })

  it('chỉ đổi giá trị sau khi ngừng gõ 300ms', () => {
    const { result, rerender } = renderHook(({ value }) => useDebouncedValue(value), {
      initialProps: { value: '' },
    })

    rerender({ value: 'l' })
    act(() => vi.advanceTimersByTime(200))
    rerender({ value: 'la' })
    act(() => vi.advanceTimersByTime(200))
    rerender({ value: 'lan' })
    act(() => vi.advanceTimersByTime(299))
    expect(result.current).toBe('')

    act(() => vi.advanceTimersByTime(1))
    expect(result.current).toBe('lan')
  })
})
