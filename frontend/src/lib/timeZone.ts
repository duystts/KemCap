/** Độ lệch UTC dạng ngắn của múi giờ tại thời điểm `at`, ví dụ "GMT+7" cho Asia/Ho_Chi_Minh. */
export function utcOffsetLabel(timeZone: string, at: Date = new Date()): string {
  try {
    const part = new Intl.DateTimeFormat('en-US', { timeZone, timeZoneName: 'shortOffset' })
      .formatToParts(at)
      .find((p) => p.type === 'timeZoneName')
    // ICU mới (Node trên CI) ghi "GMT+0" cho độ lệch 0; đưa về "GMT" cho mọi môi trường giống nhau
    return part ? part.value.replace(/^GMT[+-]0$/, 'GMT') : timeZone
  } catch {
    return timeZone
  }
}
