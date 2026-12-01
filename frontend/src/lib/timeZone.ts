/** Độ lệch UTC dạng ngắn của múi giờ tại thời điểm `at`, ví dụ "GMT+7" cho Asia/Ho_Chi_Minh. */
export function utcOffsetLabel(timeZone: string, at: Date = new Date()): string {
  try {
    const part = new Intl.DateTimeFormat('en-US', { timeZone, timeZoneName: 'shortOffset' })
      .formatToParts(at)
      .find((p) => p.type === 'timeZoneName')
    return part?.value ?? timeZone
  } catch {
    return timeZone
  }
}
