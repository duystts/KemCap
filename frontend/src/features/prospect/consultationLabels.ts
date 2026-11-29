import type { ConsultationStatus } from '@/lib/api/types'

/** Nhãn trạng thái yêu cầu tư vấn (FR-S21): "đang mở" = Mới hoặc Đã liên hệ (spec M-12). */
export const CONSULTATION_STATUS_LABEL: Record<ConsultationStatus, string> = {
  NEW: 'Mới',
  CONTACTED: 'Đã liên hệ',
  CLOSED: 'Đã đóng',
}
