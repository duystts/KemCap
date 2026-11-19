import { ERROR_MESSAGES, errorMessage } from '@/components/useApiErrorToast'
import { ApiError } from '@/lib/api/client'

/** 429 RATE_LIMITED: thông điệp tiếng Việt kèm số phút chờ nếu backend cho biết (002 NFR-SEC-05). */
export function signupErrorMessage(error: unknown): string {
  if (error instanceof ApiError && error.code === 'RATE_LIMITED') {
    const seconds = Number(error.details.retryAfterSeconds)
    if (Number.isFinite(seconds) && seconds > 0) {
      return `Bạn thao tác quá nhiều lần. Vui lòng thử lại sau khoảng ${Math.ceil(seconds / 60)} phút.`
    }
    return ERROR_MESSAGES.RATE_LIMITED
  }
  return errorMessage(error)
}
