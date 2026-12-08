import type { TestAssignment } from '@/lib/api/types'

/** Trạng thái hiển thị của một lần giao (theo lượt làm của lần giao, nếu có). */
export function assignmentStatusLabel(a: TestAssignment): string {
  if (a.cancelledAt) return 'Đã hủy'
  switch (a.attemptStatus) {
    case null:
      return 'Chưa làm'
    case 'IN_PROGRESS':
      return 'Đang làm'
    case 'AWAITING_GRADING':
      return 'Chờ chấm tự luận'
    case 'COMPLETED':
      return 'Đã có điểm'
  }
}

/** Điểm 0–10 với một chữ số thập phân, dấu phẩy kiểu Việt Nam. */
export function formatScore10(score10: number): string {
  return score10.toLocaleString('vi-VN', { minimumFractionDigits: 1, maximumFractionDigits: 1 })
}

/** Lần giao đã qua hạn mà chưa nộp. */
export function isOverdue(a: TestAssignment, now: number = Date.now()): boolean {
  return (
    a.dueAt != null &&
    new Date(a.dueAt).getTime() < now &&
    (a.attemptStatus == null || a.attemptStatus === 'IN_PROGRESS')
  )
}
