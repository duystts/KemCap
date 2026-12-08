import type {
  CefrResult,
  TestKnowledge,
  TestPurpose,
  TestScope,
  TestSkill,
  TestStatus,
  VocabLevel,
  WordCefr,
} from '@/lib/api/types'

// Nhãn tiếng Việt của bài kiểm tra (002), dùng chung cho soạn bài, làm bài, chấm và giao bài.

export const SKILL_LABEL: Record<TestSkill, string> = {
  LISTENING: 'Nghe',
  READING: 'Đọc',
  GRAMMAR_VOCAB: 'Ngữ pháp và từ vựng',
  WRITING: 'Viết',
  SPEAKING: 'Nói',
}

/** Loại kiến thức của câu (FR-S29). */
export const KNOWLEDGE_LABEL: Record<TestKnowledge, string> = {
  GRAMMAR: 'Ngữ pháp',
  VOCAB: 'Từ vựng',
  COMPREHENSION: 'Hiểu nghĩa',
}

export const PURPOSE_LABEL: Record<TestPurpose, string> = {
  PLACEMENT: 'Test đầu vào',
  TEACHING: 'Dạy học',
  BOTH: 'Cả hai',
}

export const SCOPE_LABEL: Record<TestScope, string> = {
  LIBRARY: 'Thư viện chung',
  PRIVATE: 'Bài riêng',
}

export const STATUS_LABEL: Record<TestStatus, string> = {
  DRAFT: 'Nháp',
  PUBLISHED: 'Đã xuất bản',
  UNPUBLISHED: 'Gỡ xuất bản',
}

export const STATUS_CLASS: Record<TestStatus, string> = {
  DRAFT: 'bg-amber-100 text-amber-800',
  PUBLISHED: 'bg-emerald-100 text-emerald-800',
  UNPUBLISHED: 'bg-slate-100 text-slate-700',
}

/** Định dạng điểm kiểu Việt Nam: 2,5 thay cho 2.5. */
export function formatPoints(value: number): string {
  return value.toLocaleString('vi-VN', { maximumFractionDigits: 2 })
}

/** Thứ tự hiển thị năm kỹ năng ở bảng kết quả. */
export const SKILL_ORDER: TestSkill[] = [
  'LISTENING',
  'READING',
  'GRAMMAR_VOCAB',
  'WRITING',
  'SPEAKING',
]

/** Nhãn mức CEFR của kết quả, mức từ vựng hoặc mức của từ: "Dưới A1", "Trên B2" (FR-S17, R-21). */
export function cefrLabel(level: CefrResult | VocabLevel | WordCefr | null | undefined): string {
  if (!level) return '—'
  if (level === 'BELOW_A1') return 'Dưới A1'
  if (level === 'ABOVE_B2') return 'Trên B2'
  return level
}
