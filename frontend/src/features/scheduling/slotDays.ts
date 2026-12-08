/**
 * Chia ngày cho SlotPicker theo múi giờ người xem thay vì UTC: khung giờ 06:00 sáng giờ Việt Nam
 * (23:00Z hôm trước) phải nằm ở đúng ngày người dùng thấy.
 */

export const DEFAULT_TIME_ZONE = 'Asia/Ho_Chi_Minh'

/** Ngày lịch "YYYY-MM-DD" của thời điểm `at` theo `timeZone`. */
export function zonedDateString(at: Date, timeZone: string): string {
  // en-CA cho dạng YYYY-MM-DD
  return new Intl.DateTimeFormat('en-CA', {
    timeZone,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(at)
}

/** Cộng `days` ngày lịch vào "YYYY-MM-DD" (không phụ thuộc múi giờ máy). */
export function addDays(dateString: string, days: number): string {
  const [y, m, d] = dateString.split('-').map(Number)
  return new Date(Date.UTC(y, m - 1, d + days)).toISOString().slice(0, 10)
}

/** Độ lệch (ms) của `timeZone` so với UTC tại thời điểm `at`. */
function offsetMs(at: Date, timeZone: string): number {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone,
    hourCycle: 'h23',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  }).formatToParts(at)
  const get = (type: string) => Number(parts.find((p) => p.type === type)?.value)
  const wall = Date.UTC(
    get('year'),
    get('month') - 1,
    get('day'),
    get('hour'),
    get('minute'),
    get('second'),
  )
  return wall - Math.floor(at.getTime() / 1000) * 1000
}

/** Thời điểm UTC của 00:00 ngày `dateString` theo `timeZone`. */
export function startOfZonedDay(dateString: string, timeZone: string): Date {
  const [y, m, d] = dateString.split('-').map(Number)
  const guess = Date.UTC(y, m - 1, d)
  const first = guess - offsetMs(new Date(guess), timeZone)
  // lặp lại một lần cho múi giờ có giờ mùa hè đổi quanh nửa đêm
  return new Date(guess - offsetMs(new Date(first), timeZone))
}

/** Khoảng [00:00 ngày đó, 00:00 ngày sau) theo `timeZone`, dạng ISO UTC để gửi API slot. */
export function zonedDayRange(dateString: string, timeZone: string): { from: string; to: string } {
  return {
    from: startOfZonedDay(dateString, timeZone).toISOString(),
    to: startOfZonedDay(addDays(dateString, 1), timeZone).toISOString(),
  }
}

/** Ngày lịch hiển thị trên thanh chọn ngày (thứ, ngày/tháng) — định dạng theo chính ngày lịch đó. */
export function dayLabels(dateString: string) {
  const noonUtc = new Date(`${dateString}T12:00:00Z`)
  return {
    dayOfWeek: noonUtc.toLocaleDateString('vi-VN', { weekday: 'short', timeZone: 'UTC' }),
    dayAndMonth: noonUtc.toLocaleDateString('vi-VN', {
      day: '2-digit',
      month: '2-digit',
      timeZone: 'UTC',
    }),
  }
}
