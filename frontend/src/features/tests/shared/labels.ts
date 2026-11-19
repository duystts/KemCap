import type { TestPurpose, TestScope, TestSkill, TestStatus } from '@/lib/api/types'

// Nhãn tiếng Việt của bài kiểm tra (002), dùng chung cho soạn bài, làm bài, chấm và giao bài.

export const SKILL_LABEL: Record<TestSkill, string> = {
  LISTENING: 'Nghe',
  READING: 'Đọc',
  GRAMMAR_VOCAB: 'Ngữ pháp và từ vựng',
  WRITING: 'Viết',
  SPEAKING: 'Nói',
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
