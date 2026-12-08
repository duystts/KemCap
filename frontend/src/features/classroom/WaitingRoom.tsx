import { useEffect, useRef, useState } from 'react'
import { Button } from '@/components/ui/button'
import { formatDateTime } from '@/components/DateTimeText'
import { formatCountdown, roomOpensAt } from './countdown'

/** Đã tới giờ mở mà máy chủ chưa cho vào (đồng hồ máy lệch): thử lại sau mỗi khoảng này. */
const RETRY_MS = 10_000

interface WaitingRoomProps {
  startsAt: string
  timeZone: string
  /** Gọi khi tới giờ mở phòng (và lặp lại mỗi 10 giây nếu vẫn chưa vào được). */
  onOpen: () => void
  onBack: () => void
}

/** Phòng chờ khi vào phòng học sớm hơn giờ mở (CRS-002), thay cho màn báo lỗi. */
export default function WaitingRoom({ startsAt, timeZone, onOpen, onBack }: WaitingRoomProps) {
  const opensAt = roomOpensAt(startsAt)
  const [now, setNow] = useState(() => Date.now())
  const remaining = opensAt - now
  const isOpen = remaining <= 0
  const onOpenRef = useRef(onOpen)
  useEffect(() => {
    onOpenRef.current = onOpen
  }, [onOpen])

  useEffect(() => {
    if (isOpen) return
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [isOpen])

  useEffect(() => {
    if (!isOpen) return
    onOpenRef.current()
    const timer = setInterval(() => onOpenRef.current(), RETRY_MS)
    return () => clearInterval(timer)
  }, [isOpen])

  return (
    <div className="fixed-palette h-dvh w-screen bg-slate-950 text-white flex flex-col items-center justify-center p-4 text-center">
      <h2 className="text-xl">Phòng chờ</h2>
      <p className="text-sm text-slate-300 max-w-md mt-2">
        Buổi học bắt đầu lúc {formatDateTime(startsAt, timeZone)}. Phòng học sẽ mở trước giờ học 10
        phút.
      </p>
      <p className="mt-6 text-sm text-slate-300">
        {isOpen ? 'Phòng sắp mở, đang kết nối…' : 'Thời gian còn lại:'}
      </p>
      {!isOpen && (
        <p className="mt-1 text-3xl tabular-nums" aria-live="off">
          {formatCountdown(remaining)}
        </p>
      )}
      <p className="text-xs text-slate-400 max-w-md mt-4 mb-6">
        Cứ để trang này mở, tới giờ hệ thống tự đưa bạn vào phòng.
      </p>
      <Button variant="outline" className="text-slate-900" onClick={onBack}>
        Quay lại lịch học
      </Button>
    </div>
  )
}
