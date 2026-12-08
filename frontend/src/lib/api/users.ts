import { api, ApiError } from './client'
import type { Role, SignupSource, UserStatus } from './types'

export type { SignupSource, UserStatus }

export interface UserItem {
  id: string
  email: string
  fullName: string
  phone?: string | null
  role: Role
  status: UserStatus
  dateOfBirth?: string | null
  lastLoginAt?: string | null
  anonymized: boolean
  /** 002 FR-S06 */
  signupSource?: SignupSource
}

export interface CreateUserData {
  email: string
  fullName: string
  role: Role
  phone?: string
  dateOfBirth?: string
}

export interface GuardianConsentData {
  guardianName: string
  relationship: string
  guardianContact: string
  consentedOn: string // YYYY-MM-DD
}

export function fetchUsers(params?: {
  role?: Role
  status?: UserStatus
  /** 002: lọc theo nguồn tài khoản */
  source?: SignupSource
  q?: string
}): Promise<UserItem[]> {
  const query = new URLSearchParams()
  if (params?.role) query.set('role', params.role)
  if (params?.status) query.set('status', params.status)
  if (params?.source) query.set('source', params.source)
  if (params?.q) query.set('q', params.q)
  const qs = query.toString()
  return api<UserItem[]>(qs ? `/users?${qs}` : '/users')
}

export function fetchUser(id: string): Promise<UserItem> {
  return api<UserItem>(`/users/${id}`)
}

export function createUser(data: CreateUserData): Promise<UserItem> {
  return api<UserItem>('/users', {
    method: 'POST',
    body: data,
  })
}

/** 002: `POST /users` trả 409 EMAIL_TAKEN kèm `existingUserId` để giáo vụ mở hồ sơ đã có. */
export function existingUserIdFromError(error: unknown): string | null {
  if (error instanceof ApiError && error.code === 'EMAIL_TAKEN') {
    const id = error.details.existingUserId
    return typeof id === 'string' ? id : null
  }
  return null
}

export function updateUserStatus(id: string, status: 'ACTIVE' | 'INACTIVE'): Promise<UserItem> {
  return api<UserItem>(`/users/${id}/status`, {
    method: 'PATCH',
    body: { status },
  })
}

export function resendInvite(id: string): Promise<void> {
  return api<void>(`/users/${id}/resend-invite`, {
    method: 'POST',
  })
}

export function fetchGuardianConsent(studentId: string): Promise<GuardianConsentData | null> {
  return api<GuardianConsentData>(`/students/${studentId}/guardian-consent`)
}

export function saveGuardianConsent(
  studentId: string,
  data: GuardianConsentData,
): Promise<GuardianConsentData> {
  return api<GuardianConsentData>(`/students/${studentId}/guardian-consent`, {
    method: 'PUT',
    body: data,
  })
}
