/** Phòng học mở trước giờ học 10 phút (khớp `roomOpenBefore` của JoinService ở backend). */
export const ROOM_OPENS_BEFORE_MS = 10 * 60 * 1000

export function roomOpensAt(startsAt: string): number {
  return new Date(startsAt).getTime() - ROOM_OPENS_BEFORE_MS
}

const pad = (n: number) => String(n).padStart(2, '0')

/**
 * Thời gian còn lại tới lúc mở phòng (CRS-002): "1 ngày 03 giờ 20 phút", "02 giờ 15 phút",
 * "05 phút 30 giây". Hết giờ trả chuỗi rỗng.
 */
export function formatCountdown(ms: number): string {
  if (ms <= 0) return ''
  const totalSeconds = Math.ceil(ms / 1000)
  const days = Math.floor(totalSeconds / 86_400)
  const hours = Math.floor((totalSeconds % 86_400) / 3600)
  const minutes = Math.floor((totalSeconds % 3600) / 60)
  const seconds = totalSeconds % 60
  if (days > 0) return `${days} ngày ${pad(hours)} giờ ${pad(minutes)} phút`
  if (hours > 0) return `${pad(hours)} giờ ${pad(minutes)} phút`
  return `${pad(minutes)} phút ${pad(seconds)} giây`
}
