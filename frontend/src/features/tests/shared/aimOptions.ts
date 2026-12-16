import type { PlacementGoalType, SelfAssessedLevel } from '@/lib/api/types'

export interface GoalPreset {
  label: string
  targetCefr: string
}

export interface GoalTypeOption {
  value: PlacementGoalType
  label: string
  description: string
  presets: GoalPreset[]
}

export const GOAL_TYPE_OPTIONS: GoalTypeOption[] = [
  {
    value: 'COMMUNICATION',
    label: 'Giao tiếp hàng ngày',
    description: 'Tự tin nghe nói, phản xạ tự nhiên và phát âm chuẩn',
    presets: [
      { label: 'Giao tiếp cơ bản (A2)', targetCefr: 'A2' },
      { label: 'Giao tiếp tự tin (B1)', targetCefr: 'B1' },
      { label: 'Giao tiếp lưu loát (B2)', targetCefr: 'B2' },
    ],
  },
  {
    value: 'IELTS',
    label: 'Luyện thi IELTS',
    description: 'Cân bằng 4 kỹ năng học thuật và chiến lược làm bài',
    presets: [
      { label: 'IELTS 5.5', targetCefr: 'B2' },
      { label: 'IELTS 6.5', targetCefr: 'B2' },
      { label: 'IELTS 7.0+', targetCefr: 'C1' },
    ],
  },
  {
    value: 'TOEIC',
    label: 'Luyện thi TOEIC',
    description: 'Tăng tốc Nghe - Đọc và từ vựng môi trường làm việc',
    presets: [
      { label: 'TOEIC 550', targetCefr: 'B1' },
      { label: 'TOEIC 700', targetCefr: 'B1' },
      { label: 'TOEIC 800+', targetCefr: 'B2' },
    ],
  },
  {
    value: 'BUSINESS',
    label: 'Tiếng Anh công sở',
    description: 'Họp hành, thuyết trình, email và phỏng vấn chuyên nghiệp',
    presets: [
      { label: 'Làm việc cơ bản (B1)', targetCefr: 'B1' },
      { label: 'Họp & thuyết trình (B2)', targetCefr: 'B2' },
      { label: 'Đàm phán nâng cao (C1)', targetCefr: 'C1' },
    ],
  },
  {
    value: 'KIDS',
    label: 'Thiếu nhi / Học sinh',
    description: 'Xây nền tảng phát âm, từ vựng và phản xạ sinh động',
    presets: [
      { label: 'Nền tảng Starters (A1)', targetCefr: 'A1' },
      { label: 'Movers / Flyers (A2)', targetCefr: 'A2' },
      { label: 'Học sinh THCS (B1)', targetCefr: 'B1' },
    ],
  },
  {
    value: 'OTHER',
    label: 'Mục tiêu khác',
    description: 'Du học, du lịch hoặc cải thiện toàn diện theo nhu cầu riêng',
    presets: [
      { label: 'Nâng lên A2', targetCefr: 'A2' },
      { label: 'Nâng lên B1', targetCefr: 'B1' },
      { label: 'Nâng lên B2', targetCefr: 'B2' },
    ],
  },
]

export const GOAL_TYPE_LABEL: Record<string, string> = Object.fromEntries(
  GOAL_TYPE_OPTIONS.map((g) => [g.value, g.label]),
)

export const SELF_LEVEL_OPTIONS: {
  value: SelfAssessedLevel
  label: string
  hint: string
}[] = [
  { value: 'BEGINNER', label: 'Mới bắt đầu', hint: 'Chưa biết hoặc mới làm quen (A1)' },
  { value: 'ELEMENTARY', label: 'Cơ bản', hint: 'Hiểu câu đơn giản, giao tiếp ngắn (A1–A2)' },
  { value: 'INTERMEDIATE', label: 'Trung cấp', hint: 'Đọc hiểu & trao đổi ý chính (B1)' },
  { value: 'UPPER_INTERMEDIATE', label: 'Khá', hint: 'Thảo luận mạch lạc nhiều chủ đề (B2)' },
  { value: 'ADVANCED', label: 'Nâng cao', hint: 'Sử dụng linh hoạt, hướng tới C1–C2' },
]

export const SELF_LEVEL_LABEL: Record<string, string> = Object.fromEntries(
  SELF_LEVEL_OPTIONS.map((l) => [l.value, l.label]),
)

export const CEFR_TARGET_OPTIONS = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2'] as const
