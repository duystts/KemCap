import { ApiError } from '@/lib/api/client'

/** Cùng một thông điệp cho 404 và 409 trên bản nháp (P-3, M-4). */
export const DRAFT_CHANGED_MESSAGE = 'Bản nháp vừa thay đổi, vui lòng tải lại'

/** Khóa cache trạng thái nháp, dùng chung cho panel và nhãn ở hồ sơ học viên. */
export const pathDraftKey = (studentId: string) => ['path-draft', studentId] as const

/** 404 (nháp đã bị bỏ/thay) hoặc 409 (sửa chồng, nháp vừa được tạo) → báo tải lại. */
export function isDraftChanged(error: unknown): boolean {
  return (
    error instanceof ApiError &&
    (error.status === 404 ||
      (error.status === 409 &&
        (error.code === 'CONCURRENT_MODIFICATION' || error.code === 'PATH_DRAFT_EXISTS')))
  )
}
