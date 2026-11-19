import { http, HttpResponse } from 'msw'
import type { StudentStatus } from '@/lib/api/types'

const API = '*/api/v1'

/**
 * Mock tự đăng ký và xác thực email (002, U2). U1 chỉ để tối thiểu `GET /me/student-status` cho
 * menu học viên; U2 bổ sung `register`, `verify-email`, `resend-verification`.
 */
export const authSignupHandlers = [
  http.get(`${API}/me/student-status`, () =>
    HttpResponse.json<StudentStatus>({ prospect: false, pendingSelfEnrollmentId: null }),
  ),
]
