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

  // Mã lỗi mới 2026-11-25 (contracts, mục "Mã lỗi mới (2026-11-25)")
  it.each(['TOPIC_NAME_TAKEN'])('%s (bổ sung 2026-11-25) có thông điệp tiếng Việt', (code) => {
    expect(ERROR_MESSAGES[code]?.trim()).toBeTruthy()
    expect(ERROR_MESSAGES[code]).not.toBe(code)
  })

  // bổ sung 2026-11-25 (contracts/rest-api.md, "Mã lỗi mới (2026-11-25)")
  it('TEACHER_MISMATCH có thông điệp tiếng Việt', () => {
    expect(ERROR_MESSAGES.TEACHER_MISMATCH?.trim()).toBeTruthy()
    const error = new ApiError(409, 'TEACHER_MISMATCH', 'TEACHER_MISMATCH')
    expect(errorMessage(error)).toBe(ERROR_MESSAGES.TEACHER_MISMATCH)
  })

  // 003 — bản nháp lộ trình (contracts/rest-api.md của 003, "Mã lỗi mới")
  it.each(['PATH_DRAFT_EXISTS', 'NO_PLACEMENT_RESULT', 'PATH_DRAFT_EMPTY'])(
    '%s (003) có thông điệp tiếng Việt',
    (code) => {
      expect(ERROR_MESSAGES[code]?.trim()).toBeTruthy()
      expect(errorMessage(new ApiError(422, code, code))).toBe(ERROR_MESSAGES[code])
    },
  )

  it('dùng bảng thông điệp khi server chỉ trả mã', () => {
    const error = new ApiError(429, 'RATE_LIMITED', 'RATE_LIMITED')
    expect(errorMessage(error)).toBe(ERROR_MESSAGES.RATE_LIMITED)
  })
})
