// Tách từ cho phần đánh dấu từ chưa hiểu (FR-S30, research R-21).

/** Tối đa số từ mỗi câu theo contract. */
export const MAX_WORDS_PER_QUESTION = 50

export interface WordToken {
  text: string
  /** Dạng chuẩn (chữ thường, nháy thẳng) khi là một từ; `null` với khoảng trắng, dấu câu, số. */
  word: string | null
}

/**
 * Cùng regex với "từ đã hiển thị" ở backend (`PaperWords.WORD`, review B3b F5): chữ Latin không
 * dấu, nối bằng nháy; không dính chữ cái khác ở hai đầu. Gạch nối tách thành hai từ, từ có chữ có
 * dấu (tiếng Việt, `café`) không bấm được — nên mọi từ đánh dấu được đều được tính mức từ vựng.
 */
const WORD_RE = /(?<!\p{L})[A-Za-z]+(?:['’][A-Za-z]+)*(?!\p{L})/gu

export function normalizeWord(raw: string): string {
  return raw.toLowerCase().replace(/’/g, "'")
}

/** Tách văn bản thành từ và phần còn lại; ghép `text` của mọi token lại được đúng văn bản gốc. */
export function tokenize(text: string): WordToken[] {
  const tokens: WordToken[] = []
  let last = 0
  for (const match of text.matchAll(WORD_RE)) {
    const start = match.index ?? 0
    if (start > last) tokens.push({ text: text.slice(last, start), word: null })
    tokens.push({ text: match[0], word: normalizeWord(match[0]) })
    last = start + match[0].length
  }
  if (last < text.length) tokens.push({ text: text.slice(last), word: null })
  return tokens
}
