/** Số từ của câu trả lời tự luận (tách theo khoảng trắng), dùng chung cho người làm và người chấm. */
export function countWords(text: string): number {
  const trimmed = text.trim()
  return trimmed ? trimmed.split(/\s+/).length : 0
}
