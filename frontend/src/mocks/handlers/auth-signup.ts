import { http, HttpResponse } from 'msw'
import type { StudentStatus, VerifyEmailResponse } from '@/lib/api/types'

const API = '*/api/v1'

const problem = (status: number, code: string, detail: string) =>
  HttpResponse.json({ status, code, detail }, { status })

/**
 * Mock tự đăng ký và xác thực email (002, U2). Thử ở dev:
 * - `/verify-email?token=expired` → 410; `token=child` → chờ người giám hộ; token khác → ACTIVE.
 * - Đăng nhập bằng `chuaxacthuc@demo.local` → 403 `EMAIL_NOT_VERIFIED`, `duoi16@demo.local` → 403
 *   `GUARDIAN_CONSENT_PENDING`, `ngung@demo.local` → 403 `ACCOUNT_DEACTIVATED`; email khác đi tiếp tới mock đăng nhập của 001.
 * - `GET /me/student-status`: `prospect: false` để menu học viên demo giữ nguyên.
 */
export const authSignupHandlers = [
  http.post(`${API}/auth/register`, () => new HttpResponse(null, { status: 202 })),

  http.post(`${API}/auth/verify-email`, async ({ request }) => {
    const { token } = (await request.json()) as { token?: string }
    if (!token || token === 'expired') {
      return problem(410, 'TOKEN_INVALID', 'Liên kết không hợp lệ, đã hết hạn hoặc đã được sử dụng')
    }
    return HttpResponse.json<VerifyEmailResponse>({
      status: token === 'child' ? 'AWAITING_GUARDIAN_CONSENT' : 'ACTIVE',
    })
  }),

  http.post(`${API}/auth/resend-verification`, () => new HttpResponse(null, { status: 202 })),

  http.post(`${API}/auth/login`, async ({ request }) => {
    const { email } = (await request.clone().json()) as { email?: string }
    if (email === 'chuaxacthuc@demo.local') {
      return problem(403, 'EMAIL_NOT_VERIFIED', 'Email chưa được xác thực')
    }
    if (email === 'ngung@demo.local') {
      return problem(
        403,
        'ACCOUNT_DEACTIVATED',
        'Tài khoản của bạn đã bị ngừng kích hoạt. Vui lòng liên hệ giáo vụ để được hỗ trợ.',
      )
    }
    if (email === 'duoi16@demo.local') {
      return problem(403, 'GUARDIAN_CONSENT_PENDING', 'Tài khoản đang chờ đồng ý của người giám hộ')
    }
    return undefined
  }),

  http.get(`${API}/me/student-status`, () =>
    HttpResponse.json<StudentStatus>({ prospect: false, pendingSelfEnrollmentId: null }),
  ),
]
