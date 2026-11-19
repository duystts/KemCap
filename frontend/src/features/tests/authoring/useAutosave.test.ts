import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { act, renderHook } from '@testing-library/react'
import { useAutosave } from './useAutosave'

interface Props {
  value: string
  revision: number
}

function deferred<T>() {
  let resolve!: (v: T) => void
  let reject!: (e: unknown) => void
  const promise = new Promise<T>((res, rej) => {
    resolve = res
    reject = rej
  })
  return { promise, resolve, reject }
}

describe('useAutosave — debounce 1,5 s (R-15, NFR-UX-01)', () => {
  beforeEach(() => vi.useFakeTimers())
  afterEach(() => vi.useRealTimers())

  function setup(save: (value: string) => Promise<unknown>) {
    return renderHook((props: Props) => useAutosave({ ...props, save }), {
      initialProps: { value: 'a', revision: 0 },
    })
  }

  it('không lưu khi chưa sửa; sửa liên tiếp chỉ lưu một lần sau 1,5 s với giá trị mới nhất', async () => {
    const save = vi.fn().mockResolvedValue(undefined)
    const { result, rerender } = setup(save)
    expect(result.current.status).toBe('idle')

    rerender({ value: 'ab', revision: 1 })
    expect(result.current.status).toBe('pending')
    await act(() => vi.advanceTimersByTimeAsync(1000))
    rerender({ value: 'abc', revision: 2 })
    await act(() => vi.advanceTimersByTimeAsync(1499))
    expect(save).not.toHaveBeenCalled()

    await act(() => vi.advanceTimersByTimeAsync(1))
    expect(save).toHaveBeenCalledTimes(1)
    expect(save).toHaveBeenCalledWith('abc')
    expect(result.current.status).toBe('saved')
  })

  it('hiện "saving" khi đang gửi; sửa trong lúc gửi thì lưu tiếp sau khi xong', async () => {
    const first = deferred<void>()
    const save = vi.fn().mockReturnValueOnce(first.promise).mockResolvedValue(undefined)
    const { result, rerender } = setup(save)

    rerender({ value: 'b', revision: 1 })
    await act(() => vi.advanceTimersByTimeAsync(1500))
    expect(result.current.status).toBe('saving')

    rerender({ value: 'bc', revision: 2 })
    await act(() => vi.advanceTimersByTimeAsync(1500))
    expect(save).toHaveBeenCalledTimes(1)

    await act(async () => first.resolve())
    await act(() => vi.advanceTimersByTimeAsync(0))
    expect(save).toHaveBeenCalledTimes(2)
    expect(save).toHaveBeenLastCalledWith('bc')
    expect(result.current.status).toBe('saved')
  })

  it('lỗi thì báo "error" và tự thử lại sau 5 s', async () => {
    const save = vi
      .fn()
      .mockRejectedValueOnce(new TypeError('offline'))
      .mockResolvedValue(undefined)
    const { result, rerender } = setup(save)
    rerender({ value: 'x', revision: 1 })
    await act(() => vi.advanceTimersByTimeAsync(1500))
    expect(result.current.status).toBe('error')
    await act(() => vi.advanceTimersByTimeAsync(5000))
    expect(save).toHaveBeenCalledTimes(2)
    expect(result.current.status).toBe('saved')
  })

  it('flush lưu ngay không chờ debounce và chỉ lưu một lần', async () => {
    const save = vi.fn().mockResolvedValue(undefined)
    const { result, rerender } = setup(save)
    rerender({ value: 'y', revision: 1 })
    await act(() => result.current.flush())
    expect(save).toHaveBeenCalledTimes(1)
    await act(() => vi.advanceTimersByTimeAsync(3000))
    expect(save).toHaveBeenCalledTimes(1)
    await act(() => result.current.flush())
    expect(save).toHaveBeenCalledTimes(1)
  })

  it('rời trang khi còn thay đổi chưa lưu thì gửi ngay', () => {
    const save = vi.fn().mockResolvedValue(undefined)
    const { rerender, unmount } = setup(save)
    rerender({ value: 'z', revision: 1 })
    unmount()
    expect(save).toHaveBeenCalledWith('z')
  })

  it('đóng tab khi còn thay đổi chưa lưu thì trình duyệt hỏi lại; đã lưu thì không (F3)', async () => {
    const save = vi.fn().mockResolvedValue(undefined)
    const { rerender, result } = setup(save)
    const fire = () => {
      const event = new Event('beforeunload', { cancelable: true })
      window.dispatchEvent(event)
      return event.defaultPrevented
    }
    expect(fire()).toBe(false)
    rerender({ value: 'w', revision: 1 })
    expect(fire()).toBe(true)
    await act(() => result.current.flush())
    expect(fire()).toBe(false)
  })
})
