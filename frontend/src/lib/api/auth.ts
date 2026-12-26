import { api, setAccessToken } from './client'
import type { Me, RegisterRequest, TokenResponse, VerifyEmailResponse } from './types'

export const authApi = {
  async login(email: string, password: string) {
    const data = await api<TokenResponse>('/auth/login', {
      method: 'POST',
      body: { email, password },
      auth: false,
    })
    setAccessToken(data.accessToken)
    return data
  },
  async logout() {
    try {
      await api<void>('/auth/logout', { method: 'POST', auth: false })
    } finally {
      setAccessToken(null)
    }
  },
  acceptInvite(token: string, password: string, acceptedPolicyVersion: string) {
    return api<void>('/auth/accept-invite', {
      method: 'POST',
      body: { token, password, acceptedPolicyVersion },
      auth: false,
    })
  },
  forgotPassword(email: string) {
    return api<void>('/auth/forgot-password', { method: 'POST', body: { email }, auth: false })
  },
  resetPassword(token: string, newPassword: string) {
    return api<void>('/auth/reset-password', {
      method: 'POST',
      body: { token, newPassword },
      auth: false,
    })
  },
  me() {
    return api<Me>('/me')
  },
  updateMe(data: { fullName?: string; phone?: string; timezone?: string }) {
    return api<Me>('/me', { method: 'PATCH', body: data })
  },
  changePassword(data: { currentPassword: string; newPassword: string }) {
    return api<void>('/me/change-password', { method: 'POST', body: data })
  },
  /** 002: luôn 202 khi dữ liệu hợp lệ (không lộ email đã tồn tại); 429 RATE_LIMITED. */
  register(data: RegisterRequest) {
    return api<void>('/auth/register', { method: 'POST', body: data, auth: false })
  },
  /** 002: 410 TOKEN_INVALID khi link hết hạn, đã dùng hoặc sai. */
  verifyEmail(token: string) {
    return api<VerifyEmailResponse>('/auth/verify-email', {
      method: 'POST',
      body: { token },
      auth: false,
    })
  },
  /** 002: luôn 202; 429 RATE_LIMITED. */
  resendVerification(email: string) {
    return api<void>('/auth/resend-verification', {
      method: 'POST',
      body: { email },
      auth: false,
    })
  },
  acceptPolicy(policyVersion: string) {
    return api<void>('/me/consents', { method: 'POST', body: { policyVersion } })
  },
  /** Public: phiên bản chính sách hiện hành (dùng ở trang chấp nhận lời mời). */
  policy() {
    return api<{ currentPolicyVersion: string }>('/auth/policy', { auth: false })
  },
}
