import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest'
import { act, renderHook } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { queueStorageKey, SAVE_STATUS_LABEL, useAnswerQueue } from './useAnswerQueue'

// NFR-REL-03, research R-18 P-6: hàng đợi câu trả lời chịu mất mạng.

// Theo dõi các lần gọi saveAnswer chưa xong để tick() chờ chúng (vẫn đi qua API client và MSW thật).
const { inflight } = vi.hoisted(() => ({ inflight: new Set<Promise<unknown>>() }))
vi.mock('@/lib/api/tests', async (importOriginal) => {
  const mod = await importOriginal<typeof import('@/lib/api/tests')>()
  return {
    ...mod,
    saveAnswer: (...args: Parameters<typeof mod.saveAnswer>) => {
      const p = mod.saveAnswer(...args)
      inflight.add(p)
      p.then(
        () => inflight.delete(p),
        () => inflight.delete(p),
      )
      return p
    },
  }
})

const ATTEMPT = 'att-q'
const URL_PATTERN = '*/api/v1/attempts/:id/answers/:questionId'

interface Received {
  at: number
  questionId: string
  body: unknown
}
let received: Received[] = []
let failuresLeft = 0
let mode: 'ok' | 'network' | 'closed' = 'ok'
/** Lỗi 4xx cố định theo câu (review B3b F2). */
let rejectFor: Record<string, { status: number; code: string; detail: string }> = {}
let tokenExpiredOnce = false
let refreshOk = true

const server = setupServer(
  http.put(URL_PATTERN, async ({ params, request }) => {
    const body = await request.json()
    received.push({ at: Date.now(), questionId: String(params.questionId), body })
    if (tokenExpiredOnce) {
      tokenExpiredOnce = false
      return HttpResponse.json(
        { status: 401, code: 'TOKEN_EXPIRED', detail: 'expired' },
        { status: 401 },
      )
    }
    const reject = rejectFor[String(params.questionId)]
    if (reject) return HttpResponse.json(reject, { status: reject.status })
    if (mode === 'closed') {
      return HttpResponse.json(
        { status: 409, code: 'ATTEMPT_CLOSED', detail: 'closed' },
        { status: 409 },
      )
    }
    if (mode === 'network' || failuresLeft > 0) {
      failuresLeft--
      return HttpResponse.error()
    }
    return new HttpResponse(null, { status: 204 })
  }),
  http.post('*/api/v1/auth/refresh', () =>
    refreshOk
      ? HttpResponse.json({ accessToken: 'fresh', expiresIn: 900 })
      : HttpResponse.json({ status: 401, code: 'TOKEN_INVALID' }, { status: 401 }),
  ),
)

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
/** Giờ (đồng hồ giả) chạy của mỗi setTimeout còn chờ, để tick() nhảy thẳng tới timer kế tiếp. */
const timerDue = new Map<unknown, number>()

beforeEach(() => {
  vi.useFakeTimers()
  timerDue.clear()
  const fakeSetTimeout = globalThis.setTimeout
  const fakeClearTimeout = globalThis.clearTimeout
  globalThis.setTimeout = ((handler: (...a: unknown[]) => void, ms = 0, ...args: unknown[]) => {
    const id: unknown = fakeSetTimeout(() => {
      timerDue.delete(id)
      handler(...args)
    }, ms)
    timerDue.set(id, Date.now() + Math.max(0, ms))
    return id
  }) as typeof setTimeout
  globalThis.clearTimeout = ((id: Parameters<typeof clearTimeout>[0]) => {
    timerDue.delete(id)
    fakeClearTimeout(id)
  }) as typeof clearTimeout
  received = []
  failuresLeft = 0
  mode = 'ok'
  rejectFor = {}
  tokenExpiredOnce = false
  refreshOk = true
  sessionStorage.clear()
})
afterEach(() => {
  vi.useRealTimers()
  vi.restoreAllMocks()
  server.resetHandlers()
})
afterAll(() => server.close())

/** Chờ mọi request đang bay xong thật (MSW chạy trên event loop thật) trong khi đồng hồ giả đứng yên. */
async function settle() {
  do {
    await Promise.allSettled([...inflight])
    for (let i = 0; i < 10; i++) await Promise.resolve()
  } while (inflight.size > 0)
}

/**
 * Đẩy đồng hồ giả tới từng timer kế tiếp; sau mỗi bước dừng đồng hồ chờ request đang bay xong rồi
 * mới đi tiếp. `advanceTimersByTimeAsync(ms)` một lần thì đồng hồ chạy trước response: máy CI chậm
 * thấy request trễ và khoảng thử lại lệch (lỗi chập chờn từ 2026-12-08).
 */
const tick = (ms: number) =>
  act(async () => {
    const end = Date.now() + ms
    await settle()
    for (let guard = 0; guard < 10_000; guard++) {
      const target = Math.min(end, ...timerDue.values())
      vi.advanceTimersByTime(Math.max(0, target - Date.now()))
      await settle()
      if (target >= end) break
    }
  })

describe('useAnswerQueue (NFR-REL-03)', () => {
  it('debounce 1 s, giá trị mới nhất theo questionId thắng', async () => {
    const { result } = renderHook(() => useAnswerQueue(ATTEMPT))
    act(() => result.current.enqueue('q1', { selectedOptionIds: ['a'] }))
    await tick(500)
    act(() => result.current.enqueue('q1', { selectedOptionIds: ['b'] }))
    act(() => result.current.enqueue('q2', { textAnswer: 'hello' }))
    expect(result.current.status).toBe('pending')
    await tick(999)
    expect(received).toHaveLength(0)
    await tick(10)
    expect(received.map((r) => [r.questionId, r.body])).toEqual([
      ['q1', { selectedOptionIds: ['b'] }],
      ['q2', { textAnswer: 'hello' }],
    ])
    expect(result.current.status).toBe('saved')
    expect(result.current.pendingCount).toBe(0)
    expect(SAVE_STATUS_LABEL.saved).toBe('Đã lưu')
  })

  it('lỗi mạng 3 lần rồi thành công: thử lại sau 1, 2, 4 giây', async () => {
    failuresLeft = 3
    const { result } = renderHook(() => useAnswerQueue(ATTEMPT))
    act(() => result.current.enqueue('q1', { selectedOptionIds: ['a'] }))
    await tick(1000)
    expect(received).toHaveLength(1)
    expect(result.current.status).toBe('retrying')
    expect(SAVE_STATUS_LABEL.retrying).toBe('Chưa lưu, đang thử lại')
    await tick(1000)
    expect(received).toHaveLength(2)
    await tick(1999)
    expect(received).toHaveLength(2)
    await tick(1)
    expect(received).toHaveLength(3)
    await tick(4000)
    expect(received).toHaveLength(4)
    expect(result.current.status).toBe('saved')
    const gaps = received.slice(1).map((r, i) => r.at - received[i].at)
    expect(gaps).toEqual([1000, 2000, 4000])
  })

  it('backoff tăng gấp đôi nhưng tối đa 10 giây', async () => {
    mode = 'network'
    const { result } = renderHook(() => useAnswerQueue(ATTEMPT))
    act(() => result.current.enqueue('q1', { textAnswer: 'x' }))
    await tick(1000)
    await tick(1000 + 2000 + 4000 + 8000 + 10000 + 10000)
    const gaps = received.slice(1).map((r, i) => r.at - received[i].at)
    expect(gaps).toEqual([1000, 2000, 4000, 8000, 10000, 10000])
  })

  it('dừng khi 409 ATTEMPT_CLOSED và báo cho trang', async () => {
    mode = 'closed'
    const onClosed = vi.fn()
    const { result } = renderHook(() => useAnswerQueue(ATTEMPT, { onClosed }))
    act(() => result.current.enqueue('q1', { textAnswer: 'x' }))
    await tick(1000)
    expect(result.current.status).toBe('closed')
    expect(onClosed).toHaveBeenCalledTimes(1)
    await tick(60_000)
    expect(received).toHaveLength(1)
  })

  it('sao lưu vào sessionStorage theo attemptId, khôi phục khi tải lại, xóa khi nộp', async () => {
    mode = 'network'
    const first = renderHook(() => useAnswerQueue(ATTEMPT))
    act(() => first.result.current.enqueue('q1', { selectedOptionIds: ['c'] }))
    expect(JSON.parse(sessionStorage.getItem(queueStorageKey(ATTEMPT)) ?? '{}')).toEqual({
      q1: { selectedOptionIds: ['c'] },
    })
    first.unmount()

    mode = 'ok'
    received = []
    const second = renderHook(() => useAnswerQueue(ATTEMPT))
    expect(second.result.current.restored).toEqual({ q1: { selectedOptionIds: ['c'] } })
    await tick(1000)
    expect(received.map((r) => r.body)).toEqual([{ selectedOptionIds: ['c'] }])
    expect(sessionStorage.getItem(queueStorageKey(ATTEMPT))).toBeNull()

    act(() => second.result.current.enqueue('q2', { textAnswer: 'y' }))
    expect(sessionStorage.getItem(queueStorageKey(ATTEMPT))).not.toBeNull()
    act(() => second.result.current.clear())
    expect(sessionStorage.getItem(queueStorageKey(ATTEMPT))).toBeNull()
    expect(second.result.current.pendingCount).toBe(0)
    // Hàng đợi riêng theo attemptId
    expect(renderHook(() => useAnswerQueue('other')).result.current.restored).toEqual({})
  })

  it('sessionStorage lỗi (chế độ riêng tư, đầy) không làm hỏng việc lưu', async () => {
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('QuotaExceededError')
    })
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('SecurityError')
    })
    const { result } = renderHook(() => useAnswerQueue(ATTEMPT))
    act(() => result.current.enqueue('q1', { textAnswer: 'z' }))
    await tick(1000)
    expect(received).toHaveLength(1)
    expect(result.current.status).toBe('saved')
  })

  it('flush gửi ngay một lượt, trả false khi còn câu chưa lưu', async () => {
    mode = 'network'
    const { result } = renderHook(() => useAnswerQueue(ATTEMPT))
    act(() => result.current.enqueue('q1', { textAnswer: 'a' }))
    let ok = true
    await act(async () => {
      ok = await result.current.flush()
    })
    expect(ok).toBe(false)
    expect(received).toHaveLength(1)
    mode = 'ok'
    await act(async () => {
      ok = await result.current.flush()
    })
    expect(ok).toBe(true)
    expect(result.current.pendingCount).toBe(0)
  })

  describe('lỗi 4xx không bao giờ làm mất câu trả lời (review B3b F2)', () => {
    const unprocessable = {
      status: 422,
      code: 'VALIDATION_FAILED',
      detail: 'Câu trả lời quá dài (tối đa 20.000 ký tự).',
    }

    it('422: giữ câu trong hàng đợi và sessionStorage, ngừng gửi câu đó, báo lỗi theo câu', async () => {
      rejectFor = { q1: unprocessable }
      const { result } = renderHook(() => useAnswerQueue(ATTEMPT))
      act(() => result.current.enqueue('q1', { textAnswer: 'rất dài' }))
      act(() => result.current.enqueue('q2', { textAnswer: 'ok' }))
      await tick(1000)
      expect(received.map((r) => r.questionId)).toEqual(['q1', 'q2'])
      expect(result.current.status).toBe('failed')
      expect(result.current.status).not.toBe('saved')
      expect(result.current.failures).toEqual([
        { questionId: 'q1', message: 'Câu trả lời quá dài (tối đa 20.000 ký tự).' },
      ])
      expect(result.current.pendingCount).toBe(1)
      expect(JSON.parse(sessionStorage.getItem(queueStorageKey(ATTEMPT)) ?? '{}')).toEqual({
        q1: { textAnswer: 'rất dài' },
      })
      // không thử lại câu lỗi vĩnh viễn
      await tick(60_000)
      expect(received).toHaveLength(2)
    })

    it('sửa câu bị lỗi thì gửi lại giá trị mới; thành công thì hết lỗi', async () => {
      rejectFor = { q1: unprocessable }
      const { result } = renderHook(() => useAnswerQueue(ATTEMPT))
      act(() => result.current.enqueue('q1', { textAnswer: 'rất dài' }))
      await tick(1000)
      expect(result.current.failures).toHaveLength(1)
      rejectFor = {}
      act(() => result.current.enqueue('q1', { textAnswer: 'ngắn' }))
      expect(result.current.failures).toEqual([])
      await tick(1000)
      expect(received.map((r) => r.body)).toEqual([
        { textAnswer: 'rất dài' },
        { textAnswer: 'ngắn' },
      ])
      expect(result.current.status).toBe('saved')
      expect(sessionStorage.getItem(queueStorageKey(ATTEMPT))).toBeNull()
    })

    it('403: giữ câu, báo lỗi; flush (trước khi nộp) thử lại một lần và trả false nếu vẫn lỗi', async () => {
      rejectFor = {
        q1: { status: 403, code: 'CONSENT_REQUIRED', detail: 'Bạn cần đồng ý chính sách.' },
      }
      const { result } = renderHook(() => useAnswerQueue(ATTEMPT))
      act(() => result.current.enqueue('q1', { selectedOptionIds: ['a'] }))
      await tick(1000)
      expect(result.current.failures).toEqual([
        { questionId: 'q1', message: 'Bạn cần đồng ý chính sách.' },
      ])
      let ok = true
      await act(async () => {
        ok = await result.current.flush()
      })
      expect(ok).toBe(false)
      expect(received).toHaveLength(2)
      expect(result.current.pendingCount).toBe(1)

      rejectFor = {}
      await act(async () => {
        ok = await result.current.flush()
      })
      expect(ok).toBe(true)
      expect(result.current.failures).toEqual([])
      expect(result.current.pendingCount).toBe(0)
    })

    it('401 TOKEN_EXPIRED: API client làm mới phiên rồi gửi lại, câu được lưu', async () => {
      tokenExpiredOnce = true
      const { result } = renderHook(() => useAnswerQueue(ATTEMPT))
      act(() => result.current.enqueue('q1', { textAnswer: 'x' }))
      await tick(1000)
      expect(received).toHaveLength(2)
      expect(result.current.status).toBe('saved')
      expect(result.current.failures).toEqual([])
    })

    it('401 và không làm mới được phiên: giữ câu, báo đăng nhập lại', async () => {
      tokenExpiredOnce = true
      refreshOk = false
      const { result } = renderHook(() => useAnswerQueue(ATTEMPT))
      act(() => result.current.enqueue('q1', { textAnswer: 'x' }))
      await tick(1000)
      expect(result.current.status).toBe('failed')
      expect(result.current.failures[0].message).toMatch(/đăng nhập lại/)
      expect(JSON.parse(sessionStorage.getItem(queueStorageKey(ATTEMPT)) ?? '{}')).toEqual({
        q1: { textAnswer: 'x' },
      })
      expect(SAVE_STATUS_LABEL.failed).not.toBe('Đã lưu')
    })
  })
})
