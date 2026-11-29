import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { ApiError } from '@/lib/api/client'
import { saveAnswer } from '@/lib/api/tests'
import { errorMessage } from '@/components/useApiErrorToast'
import type { AnswerValue } from '../shared/QuestionRenderer'

export type SaveStatus = 'idle' | 'pending' | 'saving' | 'saved' | 'retrying' | 'failed' | 'closed'

export const SAVE_STATUS_LABEL: Record<SaveStatus, string> = {
  idle: '',
  pending: 'Đang lưu…',
  saving: 'Đang lưu…',
  saved: 'Đã lưu',
  retrying: 'Chưa lưu, đang thử lại',
  failed: 'Có câu chưa lưu được',
  closed: 'Lượt làm đã đóng, không lưu thêm được',
}

const MAX_BACKOFF_MS = 10_000

/** Khóa `sessionStorage` của hàng đợi theo lượt làm (R-18 P-6). */
export function queueStorageKey(attemptId: string): string {
  return `attempt-queue:${attemptId}`
}

function readBackup(attemptId: string): Record<string, AnswerValue> {
  try {
    const raw = sessionStorage.getItem(queueStorageKey(attemptId))
    const parsed: unknown = raw ? JSON.parse(raw) : null
    return parsed && typeof parsed === 'object' ? (parsed as Record<string, AnswerValue>) : {}
  } catch {
    return {}
  }
}

function writeBackup(attemptId: string, entries: Record<string, AnswerValue>) {
  try {
    if (Object.keys(entries).length === 0) sessionStorage.removeItem(queueStorageKey(attemptId))
    else sessionStorage.setItem(queueStorageKey(attemptId), JSON.stringify(entries))
  } catch {
    // Chế độ riêng tư hoặc đầy bộ nhớ: vẫn giữ trong bộ nhớ, chỉ mất bản sao lưu
  }
}

/**
 * Lỗi tạm thời (mất mạng, 5xx, 429, 408) thì thử lại theo backoff. 4xx khác (401 khi API client đã
 * thử làm mới phiên mà không được, 403, 422…) không tự hết khi gửi lại: giữ câu trong hàng đợi và
 * bản sao lưu, ngừng gửi câu đó và báo lỗi theo câu (review B3b F2). Không bao giờ bỏ câu trả lời.
 */
function isTransient(error: unknown): boolean {
  if (!(error instanceof ApiError)) return true
  return error.status >= 500 || error.status === 429 || error.status === 408
}

function failureMessage(error: unknown): string {
  if (error instanceof ApiError && error.status === 401) {
    return 'Phiên đăng nhập đã hết, hãy đăng nhập lại. Câu trả lời vẫn được giữ trên máy này.'
  }
  return errorMessage(error)
}

/** Câu không lưu được vì lỗi không tự hết khi gửi lại. */
export interface SaveFailure {
  questionId: string
  message: string
}

interface Entry {
  answer: AnswerValue
  version: number
}

/**
 * Hàng đợi câu trả lời chưa lưu (NFR-REL-03): giá trị mới nhất theo `questionId` thắng, debounce
 * `debounceMs`, gửi lần lượt; lỗi tạm thời thì thử lại sau 1, 2, 4… tối đa 10 giây; lỗi 4xx thì giữ
 * câu và báo trong `failures`; dừng hẳn khi 409 `ATTEMPT_CLOSED`. Sao lưu vào `sessionStorage` theo
 * `attemptId` để khôi phục khi tải lại.
 */
export function useAnswerQueue(
  attemptId: string,
  { debounceMs = 1000, onClosed }: { debounceMs?: number; onClosed?: () => void } = {},
) {
  const [restored] = useState(() => readBackup(attemptId))
  const [status, setStatus] = useState<SaveStatus>('idle')
  const [pendingCount, setPendingCount] = useState(() => Object.keys(restored).length)
  const [failures, setFailures] = useState<SaveFailure[]>([])

  const pending = useRef<Map<string, Entry>>(
    new Map(Object.entries(restored).map(([id, answer]) => [id, { answer, version: 0 }])),
  )
  const version = useRef(0)
  const failureCount = useRef(0)
  /** Câu lỗi 4xx theo `version` đã gửi: không gửi lại tới khi có giá trị mới hoặc `flush`. */
  const failed = useRef<Map<string, { version: number; message: string }>>(new Map())
  const closed = useRef(false)
  const disposed = useRef(false)
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null)
  const draining = useRef<Promise<boolean> | null>(null)
  const onClosedRef = useRef(onClosed)

  useEffect(() => {
    onClosedRef.current = onClosed
  })

  const persist = useCallback(() => {
    const entries = Object.fromEntries([...pending.current].map(([id, e]) => [id, e.answer]))
    writeBackup(attemptId, entries)
    setPendingCount(pending.current.size)
  }, [attemptId])

  const syncFailures = useCallback(() => {
    setFailures([...failed.current].map(([questionId, f]) => ({ questionId, message: f.message })))
  }, [])

  const clearTimer = () => {
    if (timer.current) clearTimeout(timer.current)
    timer.current = null
  }

  const drainRef = useRef<() => Promise<boolean>>(() => Promise.resolve(true))

  const schedule = useCallback((ms: number) => {
    clearTimer()
    if (disposed.current || closed.current) return
    timer.current = setTimeout(() => void drainRef.current(), ms)
  }, [])

  /**
   * Gửi hết hàng đợi một lượt (bỏ qua câu đang lỗi 4xx với cùng giá trị); `true` khi rỗng. Lỗi tạm
   * thời thì hẹn thử lại và trả `false`; còn câu lỗi 4xx thì trạng thái `failed` và trả `false`.
   */
  const drainOnce = useCallback(async (): Promise<boolean> => {
    clearTimer()
    for (;;) {
      if (closed.current) return false
      const next = [...pending.current].find(
        ([id, e]) => failed.current.get(id)?.version !== e.version,
      )
      if (!next) break
      const [questionId, entry] = next
      setStatus('saving')
      try {
        await saveAnswer(attemptId, questionId, entry.answer)
        if (pending.current.get(questionId)?.version === entry.version) {
          pending.current.delete(questionId)
        } else {
          // Có giá trị mới hơn trong lúc gửi: đưa xuống cuối để gửi tiếp
          const newer = pending.current.get(questionId)
          pending.current.delete(questionId)
          if (newer) pending.current.set(questionId, newer)
        }
        failureCount.current = 0
        if (failed.current.delete(questionId)) syncFailures()
        persist()
      } catch (error) {
        if (error instanceof ApiError && error.code === 'ATTEMPT_CLOSED') {
          closed.current = true
          setStatus('closed')
          onClosedRef.current?.()
          return false
        }
        if (!isTransient(error)) {
          // Giữ câu trong hàng đợi và sessionStorage; chỉ ngừng gửi giá trị này
          failed.current.set(questionId, { version: entry.version, message: failureMessage(error) })
          syncFailures()
          continue
        }
        failureCount.current += 1
        if (!disposed.current) setStatus('retrying')
        schedule(Math.min(1000 * 2 ** (failureCount.current - 1), MAX_BACKOFF_MS))
        return false
      }
    }
    if (failed.current.size > 0) {
      if (!disposed.current) setStatus('failed')
      return false
    }
    if (!disposed.current) setStatus('saved')
    return true
  }, [attemptId, persist, schedule, syncFailures])

  const drain = useCallback((): Promise<boolean> => {
    if (draining.current) return draining.current
    const run = drainOnce().finally(() => {
      draining.current = null
    })
    draining.current = run
    return run
  }, [drainOnce])

  useEffect(() => {
    drainRef.current = drain
  }, [drain])

  useEffect(() => {
    disposed.current = false
    if (pending.current.size > 0) schedule(0)
    return () => {
      disposed.current = true
      clearTimer()
    }
  }, [schedule])

  const enqueue = useCallback(
    (questionId: string, answer: AnswerValue) => {
      version.current += 1
      pending.current.delete(questionId)
      pending.current.set(questionId, { answer, version: version.current })
      // Giá trị mới của câu đang lỗi thì gửi lại (vd. người làm đã rút ngắn bài viết)
      if (failed.current.delete(questionId)) syncFailures()
      persist()
      if (closed.current) return
      // Đang chờ thử lại theo backoff thì giữ lịch đó, không dồn request khi mất mạng
      if (failureCount.current > 0 && timer.current) return
      if (!draining.current) setStatus('pending')
      schedule(debounceMs)
    },
    [debounceMs, persist, schedule, syncFailures],
  )

  /**
   * Gửi ngay phần còn lại (trước khi nộp, khi hết giờ), kể cả thử lại một lần các câu đang lỗi 4xx
   * (vd. vừa đăng nhập lại hoặc đồng ý chính sách). `true` khi hàng đợi đã rỗng.
   */
  const flush = useCallback(async (): Promise<boolean> => {
    if (draining.current) await draining.current
    if (pending.current.size === 0) return true
    if (failed.current.size > 0) {
      failed.current.clear()
      syncFailures()
    }
    return drain()
  }, [drain, syncFailures])

  /** Xóa hàng đợi và bản sao lưu (sau khi nộp). */
  const clear = useCallback(() => {
    clearTimer()
    pending.current.clear()
    failed.current.clear()
    syncFailures()
    persist()
    setStatus('idle')
  }, [persist, syncFailures])

  return useMemo(
    () => ({ status, pendingCount, failures, restored, enqueue, flush, clear }),
    [status, pendingCount, failures, restored, enqueue, flush, clear],
  )
}
