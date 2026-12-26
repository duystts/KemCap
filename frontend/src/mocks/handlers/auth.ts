import { http, HttpResponse } from 'msw'
import type { Me, Role } from '@/lib/api/types'

const API = '*/api/v1'
const POLICY_VERSION = '2026-11'

interface MockUser {
  me: Me
  password: string
}

// Tài khoản demo giống IdentityDemoSeed (mật khẩu Demo@1234)
const users: MockUser[] = (
  [
    ['admin@demo.local', 'Giáo vụ Demo', 'ADMIN'],
    ['teacher1@demo.local', 'Nguyễn Thị Lan', 'TEACHER'],
    ['student1@demo.local', 'Lê Hoàng An', 'STUDENT'],
  ] as [string, string, Role][]
).map(([email, fullName, role], i) => ({
  password: 'Demo@1234',
  me: {
    id: `00000000-0000-0000-0000-00000000000${i + 1}`,
    email,
    fullName,
    phone: null,
    role,
    status: 'ACTIVE',
    timezone: 'Asia/Ho_Chi_Minh',
    consentRequired: false,
    currentPolicyVersion: POLICY_VERSION,
  },
}))

let current: MockUser | null = null

const problem = (status: number, code: string, detail: string) =>
  HttpResponse.json({ status, code, detail }, { status })

const tokenResponse = (u: MockUser) => ({
  accessToken: `mock-token-${u.me.id}`,
  user: {
    id: u.me.id,
    email: u.me.email,
    fullName: u.me.fullName,
    role: u.me.role,
    timezone: u.me.timezone,
  },
})

/** Mock nhóm identity theo contracts/rest-api.md (D4). */
export const authHandlers = [
  http.get(`${API}/auth/policy`, () => HttpResponse.json({ currentPolicyVersion: POLICY_VERSION })),
  http.post(`${API}/auth/login`, async ({ request }) => {
    const { email, password } = (await request.json()) as { email: string; password: string }
    const user = users.find((u) => u.me.email === email.toLowerCase() && u.password === password)
    if (!user) return problem(401, 'UNAUTHENTICATED', 'Email hoặc mật khẩu không đúng')
    current = user
    return HttpResponse.json(tokenResponse(user))
  }),
  http.post(`${API}/auth/refresh`, () =>
    current
      ? HttpResponse.json(tokenResponse(current))
      : problem(401, 'UNAUTHENTICATED', 'Chưa đăng nhập'),
  ),
  http.post(`${API}/auth/logout`, () => {
    current = null
    return new HttpResponse(null, { status: 204 })
  }),
  http.post(`${API}/auth/accept-invite`, () => new HttpResponse(null, { status: 204 })),
  http.post(`${API}/auth/forgot-password`, async ({ request }) => {
    // thử giao diện 429 (002): email có chữ "ratelimit" luôn bị giới hạn tần suất
    const { email } = (await request.json()) as { email?: string }
    if (email?.includes('ratelimit')) {
      return HttpResponse.json(
        { status: 429, code: 'RATE_LIMITED', detail: 'Bạn thao tác quá nhiều lần' },
        { status: 429, headers: { 'Retry-After': '120' } },
      )
    }
    return new HttpResponse(null, { status: 202 })
  }),
  http.post(`${API}/auth/reset-password`, () => new HttpResponse(null, { status: 204 })),
  http.get(`${API}/me`, () =>
    current ? HttpResponse.json(current.me) : problem(401, 'UNAUTHENTICATED', 'Chưa đăng nhập'),
  ),
  http.patch(`${API}/me`, async ({ request }) => {
    if (!current) return problem(401, 'UNAUTHENTICATED', 'Chưa đăng nhập')
    const body = (await request.json()) as {
      fullName?: string
      phone?: string
      timezone?: string
    }
    if (body.fullName !== undefined && body.fullName.trim()) {
      current.me.fullName = body.fullName.trim()
    }
    if (body.phone !== undefined) {
      current.me.phone = body.phone.trim() || null
    }
    if (body.timezone !== undefined) {
      current.me.timezone = body.timezone
    }
    return HttpResponse.json(current.me)
  }),
  http.post(`${API}/me/change-password`, async ({ request }) => {
    if (!current) return problem(401, 'UNAUTHENTICATED', 'Chưa đăng nhập')
    const body = (await request.json()) as { currentPassword: string; newPassword: string }
    if (body.currentPassword !== current.password) {
      return HttpResponse.json(
        {
          status: 400,
          code: 'VALIDATION_FAILED',
          detail: 'Dữ liệu không hợp lệ',
          errors: [{ field: 'currentPassword', message: 'Mật khẩu hiện tại không đúng' }],
        },
        { status: 400 },
      )
    }
    current.password = body.newPassword
    return new HttpResponse(null, { status: 204 })
  }),
  http.post(`${API}/me/consents`, () => {
    if (current) current.me.consentRequired = false
    return new HttpResponse(null, { status: 204 })
  }),
]
