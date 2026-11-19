import { api } from './client'
import type {
  ConsultationRequest,
  ConsultationStatus,
  CreateConsultationRequest,
  EnrollmentDto,
  EnrollmentSource,
  Offering,
  PaymentInstructions,
  StudentStatus,
} from './types'

export type CatalogStatus = 'ACTIVE' | 'INACTIVE'
export type CefrLevel = 'A1' | 'A2' | 'B1' | 'B2' | 'C1' | 'C2'
export type EnrollmentStatus = 'PENDING_PAYMENT' | 'ACTIVE' | 'COMPLETED' | 'EXPIRED' | 'CANCELLED'

export interface CourseItem {
  id: string
  name: string
  description?: string | null
  status: CatalogStatus
}

export interface PackageItem {
  id: string
  courseId: string
  name: string
  sessionMinutes: 25 | 45 | 60 | 90
  sessionCount: number
  priceVnd: number
  validityDays: number
  status: CatalogStatus
  /** 002 FR-S24: gói mở cho học viên tự đăng ký */
  openForSelfEnrollment?: boolean
}

export interface TeacherProfile {
  userId: string
  bio?: string | null
  specialties: string[]
  certificates?: string | null
}

export interface StudentProfile {
  userId: string
  selfReportedLevel?: CefrLevel | null
  occupation?: string | null
  notes?: string | null
}

export interface StudentSummary {
  id: string
  fullName: string
  email: string
  status: string
  selfReportedLevel?: CefrLevel | null
  teacherIds: string[]
  needsConsulting: boolean
}

export interface EnrollmentDetail {
  id: string
  studentId: string
  teacherId: string
  packageId: string
  sessionsTotal: number
  sessionsReserved: number
  sessionsConsumed: number
  sessionsRemaining: number
  sessionMinutes: number
  priceVnd?: number | null
  activatedAt?: string | null
  expiresAt?: string | null
  status: EnrollmentStatus
  version: number
}

export interface TeacherAssignmentHistory {
  fromTeacherId?: string | null
  toTeacherId: string
  changedBy: string
  reason: string
  changedAt: string
}

// Courses
export function fetchCourses(): Promise<CourseItem[]> {
  return api<CourseItem[]>('/courses')
}

export function createCourse(data: { name: string; description?: string }): Promise<CourseItem> {
  return api<CourseItem>('/courses', {
    method: 'POST',
    body: data,
  })
}

export function updateCourse(
  id: string,
  data: { name: string; description?: string; status?: CatalogStatus },
): Promise<CourseItem> {
  return api<CourseItem>(`/courses/${id}`, {
    method: 'PUT',
    body: data,
  })
}

// Packages
export function fetchPackages(courseId?: string): Promise<PackageItem[]> {
  const query = courseId ? `?courseId=${encodeURIComponent(courseId)}` : ''
  return api<PackageItem[]>(`/packages${query}`)
}

export function createPackage(data: {
  courseId: string
  name: string
  sessionMinutes: 25 | 45 | 60 | 90
  sessionCount: number
  priceVnd: number
  validityDays: number
}): Promise<PackageItem> {
  return api<PackageItem>('/packages', {
    method: 'POST',
    body: data,
  })
}

export function updatePackage(
  id: string,
  data: {
    name: string
    sessionMinutes: 25 | 45 | 60 | 90
    sessionCount: number
    priceVnd: number
    validityDays: number
    status?: CatalogStatus
    openForSelfEnrollment?: boolean
  },
): Promise<PackageItem> {
  return api<PackageItem>(`/packages/${id}`, {
    method: 'PUT',
    body: data,
  })
}

// Profiles
export function fetchTeacherProfile(id: string): Promise<TeacherProfile> {
  return api<TeacherProfile>(`/teachers/${id}/profile`)
}

export function updateTeacherProfile(
  id: string,
  data: { bio?: string; specialties?: string[]; certificates?: string },
): Promise<TeacherProfile> {
  return api<TeacherProfile>(`/teachers/${id}/profile`, {
    method: 'PUT',
    body: data,
  })
}

export function fetchStudentProfile(id: string): Promise<StudentProfile> {
  return api<StudentProfile>(`/students/${id}/profile`)
}

export function updateStudentProfile(
  id: string,
  data: { selfReportedLevel?: CefrLevel; occupation?: string; notes?: string },
): Promise<StudentProfile> {
  return api<StudentProfile>(`/students/${id}/profile`, {
    method: 'PUT',
    body: data,
  })
}

export function fetchStudents(params?: {
  q?: string
  teacherId?: string
  status?: string
  needsConsulting?: boolean
}): Promise<StudentSummary[]> {
  const query = new URLSearchParams()
  if (params?.q) query.set('q', params.q)
  if (params?.teacherId) query.set('teacherId', params.teacherId)
  if (params?.status) query.set('status', params.status)
  if (params?.needsConsulting !== undefined) {
    query.set('needsConsulting', String(params.needsConsulting))
  }
  const qs = query.toString()
  return api<StudentSummary[]>(qs ? `/students?${qs}` : '/students')
}

// Enrollments
export function fetchEnrollments(params?: {
  studentId?: string
  teacherId?: string
  status?: EnrollmentStatus
}): Promise<EnrollmentDetail[]> {
  const query = new URLSearchParams()
  if (params?.studentId) query.set('studentId', params.studentId)
  if (params?.teacherId) query.set('teacherId', params.teacherId)
  if (params?.status) query.set('status', params.status)
  const qs = query.toString()
  return api<EnrollmentDetail[]>(qs ? `/enrollments?${qs}` : '/enrollments')
}

export function fetchEnrollment(id: string): Promise<EnrollmentDetail> {
  return api<EnrollmentDetail>(`/enrollments/${id}`)
}

export function createEnrollment(data: {
  studentId: string
  packageId: string
  teacherId: string
  priceVnd?: number
}): Promise<EnrollmentDetail> {
  return api<EnrollmentDetail>('/enrollments', {
    method: 'POST',
    body: data,
  })
}

export function changeTeacher(
  enrollmentId: string,
  data: { teacherId: string; reason: string },
): Promise<EnrollmentDetail> {
  return api<EnrollmentDetail>(`/enrollments/${enrollmentId}/teacher`, {
    method: 'PUT',
    body: data,
  })
}

export function fetchTeacherHistory(enrollmentId: string): Promise<TeacherAssignmentHistory[]> {
  return api<TeacherAssignmentHistory[]>(`/enrollments/${enrollmentId}/teacher-history`)
}

export function extendEnrollment(
  enrollmentId: string,
  newExpiresAt: string,
): Promise<EnrollmentDetail> {
  return api<EnrollmentDetail>(`/enrollments/${enrollmentId}/extend`, {
    method: 'POST',
    body: { newExpiresAt },
  })
}

export function cancelEnrollment(enrollmentId: string, reason?: string): Promise<void> {
  return api<void>(`/enrollments/${enrollmentId}/cancel`, {
    method: 'POST',
    body: { reason },
  })
}

// ---------------------------------------------------------------------------
// 002 — học viên tiềm năng, gói mở bán, tự ghi danh, tư vấn (contracts/rest-api.md của 002)
// ---------------------------------------------------------------------------

export function getStudentStatus(): Promise<StudentStatus> {
  return api<StudentStatus>('/me/student-status')
}

export function listOfferings(): Promise<Offering[]> {
  return api<Offering[]>('/offerings')
}

export function getPaymentInstructions(): Promise<PaymentInstructions> {
  return api<PaymentInstructions>('/offerings/payment-instructions')
}

/** 409 SELF_ENROLLMENT_PENDING_EXISTS, 422 PACKAGE_NOT_OPEN. */
export function createSelfEnrollment(packageId: string): Promise<EnrollmentDto> {
  return api<EnrollmentDto>('/me/enrollments', { method: 'POST', body: { packageId } })
}

/** 409 ENROLLMENT_NOT_CANCELLABLE. */
export function cancelSelfEnrollment(enrollmentId: string): Promise<EnrollmentDto> {
  return api<EnrollmentDto>(`/me/enrollments/${enrollmentId}/cancel`, { method: 'POST' })
}

/** 409 CONSULTATION_OPEN_EXISTS. */
export function createConsultation(data: CreateConsultationRequest): Promise<ConsultationRequest> {
  return api<ConsultationRequest>('/consultation-requests', { method: 'POST', body: data })
}

export function listMyConsultations(): Promise<ConsultationRequest[]> {
  return api<ConsultationRequest[]>('/me/consultation-requests')
}

export function listConsultations(status?: ConsultationStatus): Promise<ConsultationRequest[]> {
  const query = status ? `?status=${encodeURIComponent(status)}` : ''
  return api<ConsultationRequest[]>(`/consultation-requests${query}`)
}

export function updateConsultation(
  id: string,
  data: { status: 'CONTACTED' | 'CLOSED'; handlerNote?: string },
): Promise<ConsultationRequest> {
  return api<ConsultationRequest>(`/consultation-requests/${id}`, { method: 'PATCH', body: data })
}

/** Danh sách ghi danh có bộ lọc nguồn và "chưa có giáo viên" (FR-S22). */
export function listEnrollments(params?: {
  studentId?: string
  teacherId?: string
  status?: EnrollmentStatus
  source?: EnrollmentSource
  teacherMissing?: boolean
}): Promise<EnrollmentDto[]> {
  const query = new URLSearchParams()
  if (params?.studentId) query.set('studentId', params.studentId)
  if (params?.teacherId) query.set('teacherId', params.teacherId)
  if (params?.status) query.set('status', params.status)
  if (params?.source) query.set('source', params.source)
  if (params?.teacherMissing) query.set('teacherMissing', 'true')
  const qs = query.toString()
  return api<EnrollmentDto[]>(qs ? `/enrollments?${qs}` : '/enrollments')
}

/** Phân công giáo viên, kể cả lần đầu khi `teacherId` đang null (FR-S23). */
export function assignTeacher(
  enrollmentId: string,
  data: { teacherId: string; reason?: string },
): Promise<EnrollmentDto> {
  return api<EnrollmentDto>(`/enrollments/${enrollmentId}/teacher`, { method: 'PUT', body: data })
}
