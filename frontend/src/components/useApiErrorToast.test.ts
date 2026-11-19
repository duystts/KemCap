import { describe, expect, it } from 'vitest'
import { ApiError } from '@/lib/api/client'
import { ERROR_MESSAGES, errorMessage } from './useApiErrorToast'

// 19 mã lỗi mới của 002 (contracts/rest-api.md, mục "Mã lỗi mới") — NFR-UX-03
const NEW_CODES_002 = [
  'RATE_LIMITED',
  'EMAIL_NOT_VERIFIED',
  'GUARDIAN_CONSENT_PENDING',
  'TOKEN_INVALID',
  'SELF_ENROLLMENT_PENDING_EXISTS',
  'PACKAGE_NOT_OPEN',
  'ENROLLMENT_NOT_CANCELLABLE',
  'ENROLLMENT_TEACHER_REQUIRED',
  'CONSULTATION_OPEN_EXISTS',
  'TEST_INVALID',
  'TEST_NOT_EDITABLE',
  'FILE_TYPE_NOT_ALLOWED',
  'FILE_TOO_LARGE',
  'PLACEMENT_UNAVAILABLE',
  'RETAKE_NOT_YET',
  'ATTEMPT_CLOSED',
  'POINTS_OUT_OF_RANGE',
  'PLAY_LIMIT_REACHED',
  'REVEAL_NOT_ALLOWED',
]

describe('ERROR_MESSAGES', () => {
  it('có đủ 19 mã của 002', () => {
    expect(NEW_CODES_002).toHaveLength(19)
  })

  it.each(NEW_CODES_002)('%s có thông điệp tiếng Việt', (code) => {
    expect(ERROR_MESSAGES[code]?.trim()).toBeTruthy()
    expect(ERROR_MESSAGES[code]).not.toBe(code)
  })

  it('dùng bảng thông điệp khi server chỉ trả mã', () => {
    const error = new ApiError(429, 'RATE_LIMITED', 'RATE_LIMITED')
    expect(errorMessage(error)).toBe(ERROR_MESSAGES.RATE_LIMITED)
  })
})
