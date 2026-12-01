/** Điểm bài tập 0–10, bước 0,5 (TCH-001), khớp `AssignmentScore` ở backend. */
export const SCORE_HINT = 'Điểm từ 0 đến 10, bước 0,5.'

/** Đọc ô điểm (nhận cả "8,5" lẫn "8.5"); null nếu trống, sai khoảng hoặc sai bước. */
export function parseAssignmentScore(raw: string): number | null {
  const text = raw.trim().replace(',', '.')
  if (text === '' || !/^\d+(\.\d+)?$/.test(text)) return null
  const value = Number(text)
  if (value < 0 || value > 10 || !Number.isInteger(value * 2)) return null
  return value
}

/** Hiển thị kiểu Việt Nam: 8.5 → "8,5", 8 → "8". */
export function formatAssignmentScore(score: number): string {
  return score.toLocaleString('vi-VN', { maximumFractionDigits: 1 })
}
