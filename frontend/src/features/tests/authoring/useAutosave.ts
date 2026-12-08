import { useCallback, useEffect, useMemo, useRef, useState } from 'react'

export type AutosaveStatus = 'idle' | 'pending' | 'saving' | 'saved' | 'error'

const RETRY_MS = 5000

/**
 * Tự lưu nháp (R-15): debounce `delay` sau thay đổi cuối, mỗi lần chỉ một request, thay đổi
 * phát sinh trong lúc gửi thì lưu tiếp ngay sau đó. Lỗi thì thử lại sau 5 giây. Rời trang khi còn
 * thay đổi chưa lưu thì gửi ngay (và trình duyệt hỏi lại nếu đóng tab).
 */
export function useAutosave<T>({
  value,
  revision,
  save,
  delay = 1500,
}: {
  value: T
  /** Tăng sau mỗi thay đổi; 0 = vừa tải, chưa có gì để lưu. */
  revision: number
  save: (value: T) => Promise<unknown>
  delay?: number
}) {
  const [status, setStatus] = useState<AutosaveStatus>('idle')
  const latest = useRef({ value, revision, save })
  const savedRevision = useRef(revision)
  const inFlight = useRef<Promise<void> | null>(null)
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null)

  useEffect(() => {
    latest.current = { value, revision, save }
  })

  const clearTimer = () => {
    if (timer.current) clearTimeout(timer.current)
    timer.current = null
  }

  const run = useCallback(function runSave(): Promise<void> {
    if (inFlight.current) return inFlight.current
    clearTimer()
    const { value: snapshot, revision: rev, save: doSave } = latest.current
    if (rev <= savedRevision.current) return Promise.resolve()
    setStatus('saving')
    const promise = doSave(snapshot)
      .then(
        () => {
          savedRevision.current = Math.max(savedRevision.current, rev)
          inFlight.current = null
          if (latest.current.revision > savedRevision.current) return runSave()
          setStatus('saved')
        },
        () => {
          inFlight.current = null
          setStatus('error')
          clearTimer()
          timer.current = setTimeout(() => void runSave(), RETRY_MS)
        },
      )
      .finally(() => {
        if (inFlight.current === promise) inFlight.current = null
      })
    inFlight.current = promise
    return promise
  }, [])

  useEffect(() => {
    if (revision < savedRevision.current) savedRevision.current = revision
    if (revision <= savedRevision.current) return
    if (!inFlight.current) setStatus('pending')
    clearTimer()
    timer.current = setTimeout(() => void run(), delay)
  }, [revision, delay, run])

  /** Lưu ngay mọi thay đổi còn treo (trước khi xem trước hoặc xuất bản). */
  const flush = useCallback(async () => {
    clearTimer()
    // Lặp vì có thể có thay đổi mới trong lúc đang gửi
    for (let i = 0; i < 5; i++) {
      if (inFlight.current) await inFlight.current
      if (latest.current.revision <= savedRevision.current) return
      await run()
      if (latest.current.revision <= savedRevision.current) return
    }
  }, [run])

  useEffect(() => {
    const onBeforeUnload = (event: BeforeUnloadEvent) => {
      if (latest.current.revision <= savedRevision.current) return
      event.preventDefault()
      // Trình duyệt cũ chỉ hỏi lại khi có returnValue
      event.returnValue = ''
    }
    window.addEventListener('beforeunload', onBeforeUnload)
    return () => {
      window.removeEventListener('beforeunload', onBeforeUnload)
      clearTimer()
      const { value: last, revision: rev, save: doSave } = latest.current
      if (rev <= savedRevision.current) return
      if (!inFlight.current) {
        void doSave(last).catch(() => {})
        return
      }
      void inFlight.current.then(() => {
        if (rev > savedRevision.current) return doSave(last).catch(() => {})
      })
    }
  }, [])

  const dirty = useCallback(() => latest.current.revision > savedRevision.current, [])
  return useMemo(() => ({ status, flush, dirty }), [status, flush, dirty])
}
