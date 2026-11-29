import { useEffect, useRef, useState } from 'react'

const TICK_MS = 500

/**
 * Đồng hồ làm bài theo giờ server (R-12, NFR-REL-02): `offset = serverNow − Date.now()` lấy lúc
 * nạp lượt làm, sau đó mọi phép tính dùng `Date.now() + offset`, nên đồng hồ máy lệch bao nhiêu
 * cũng không đổi thời gian còn lại. Về 0 thì gọi `onExpire` đúng một lần.
 */
export function useServerClock({
  serverNow,
  deadlineAt,
  onExpire,
}: {
  serverNow: string
  deadlineAt: string | null
  onExpire?: () => void
}): { remainingMs: number | null } {
  const [offset] = useState(() => Date.parse(serverNow) - Date.now())
  const deadline = deadlineAt ? Date.parse(deadlineAt) : null
  const compute = () => (deadline == null ? null : Math.max(0, deadline - (Date.now() + offset)))
  const [remainingMs, setRemainingMs] = useState<number | null>(compute)
  const onExpireRef = useRef(onExpire)
  const fired = useRef(false)

  useEffect(() => {
    onExpireRef.current = onExpire
  })

  useEffect(() => {
    if (deadline == null) return
    const update = () => {
      const left = Math.max(0, deadline - (Date.now() + offset))
      setRemainingMs(left)
      if (left === 0 && !fired.current) {
        fired.current = true
        onExpireRef.current?.()
      }
    }
    update()
    const timer = setInterval(update, TICK_MS)
    return () => clearInterval(timer)
  }, [deadline, offset])

  return { remainingMs }
}

/** "mm:ss" hoặc "h:mm:ss"; làm tròn lên để chỉ hiện 00:00 khi đã hết giờ thật. */
export function formatRemaining(ms: number): string {
  const total = Math.ceil(ms / 1000)
  const h = Math.floor(total / 3600)
  const m = Math.floor((total % 3600) / 60)
  const s = total % 60
  const pad = (n: number) => String(n).padStart(2, '0')
  return h > 0 ? `${h}:${pad(m)}:${pad(s)}` : `${pad(m)}:${pad(s)}`
}
