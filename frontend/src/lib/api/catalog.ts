import { api, ApiError } from './client'
import type {
  ConsultationRequest,
  ConsultationStatus,
  CreateConsultationRequest,
  EnrollmentDto,
  EnrollmentSource,
  Offering,
  PaymentInstructions,
  PublicOfferingsResponse,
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

export interface PackageDiscountTier {
  months: number
  discountPercent: number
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
  discountTiers?: PackageDiscountTier[]
}

export interface TierPricingPreview {
  months: number
  sessions: number
  validityDays: number
  listPriceVnd: number
  discountPercent: number
  finalPriceVnd: number
}

export function calculateTierPricing(
  pkg: Pick<PackageItem, 'sessionCount' | 'validityDays' | 'priceVnd'>,
  months: number,
  discountPercent: number,
): TierPricingPreview {
  const safeMonths = Math.max(1, Math.round(months))
  const safeDiscount = safeMonths === 1 ? 0 : Math.min(90, Math.max(0, discountPercent))
  const sessions = pkg.sessionCount * safeMonths
  const validityDays = pkg.validityDays * safeMonths
  const listPriceVnd = pkg.priceVnd * safeMonths
  const finalPriceVnd = Math.round((listPriceVnd * (100 - safeDiscount)) / 100)
  return {
    months: safeMonths,
    sessions,
    validityDays,
    listPriceVnd,
    discountPercent: safeDiscount,
    finalPriceVnd,
  }
}

export interface TeacherProfile {
  userId: string
  bio?: string | null
  specialties: string[]
  certificates?: string | null
  /** Link phòng họp ngoài (R-23); chỉ giáo vụ và chính giáo viên đó nhận được. */
  meetingUrl?: string | null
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
  /** null với ghi danh tự đăng ký khi học viên chưa có giáo viên phụ trách (002 FR-S22). */
  teacherId: string | null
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
  /** 002 FR-S22: nguồn ghi danh (giáo vụ tạo / học viên tự đăng ký). */
  source?: EnrollmentSource
  durationMonths?: number
  version: number
}

export interface TeacherAssignmentHistory {
  fromTeacherId?: string | null
  toTeacherId: string
  changedBy: string
  reason?: string | null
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
  /** Bỏ trống = đóng (FR-S24); tạo và mở bán trong một lần gọi. */
  openForSelfEnrollment?: boolean
  discountTiers?: PackageDiscountTier[]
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
    discountTiers?: PackageDiscountTier[]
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

/** Đặt hoặc xóa (`null`) link phòng họp ngoài của giáo viên. */
export function updateTeacherMeetingUrl(
  id: string,
  meetingUrl: string | null,
): Promise<TeacherProfile> {
  return api<TeacherProfile>(`/teachers/${id}/meeting-url`, {
    method: 'PUT',
    body: { meetingUrl },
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

/**
 * `teacherId` bỏ trống được khi học viên đã có giáo viên phụ trách (FR-S32); khác giáo viên hiện tại
 * thì backend trả 409 `TEACHER_MISMATCH`.
 */
export function createEnrollment(data: {
  studentId: string
  packageId: string
  teacherId?: string
  priceVnd?: number
  months?: number
}): Promise<EnrollmentDetail> {
  return api<EnrollmentDetail>('/enrollments', {
    method: 'POST',
    body: data,
  })
}

/**
 * Giáo viên phụ trách hiện tại của học viên: giáo viên chung của mọi ghi danh chưa hủy (FR-S32);
 * `null` khi chưa có ghi danh nào hoặc chưa phân công.
 */
export function currentTeacherId(
  enrollments: ReadonlyArray<{ status: string; teacherId?: string | null }>,
): string | null {
  return enrollments.find((e) => e.status !== 'CANCELLED' && e.teacherId)?.teacherId ?? null
}

export interface StudentTeacherChange {
  studentId: string
  teacherId: string
  enrollments: EnrollmentDetail[]
}

/**
 * Đổi giáo viên phụ trách theo học viên (FR-S32): áp dụng cho mọi ghi danh chưa hủy; buổi đã đặt
 * trong tương lai với giáo viên cũ bị hủy hệ thống. `reason` bắt buộc khi học viên đã có giáo viên.
 */
export function changeStudentTeacher(
  studentId: string,
  data: { teacherId: string; reason?: string },
): Promise<StudentTeacherChange> {
  return api<StudentTeacherChange>(`/students/${studentId}/teacher`, { method: 'PUT', body: data })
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

/** T244 (FR-S06): học viên từng có ghi danh được kích hoạt; vắng mặt = học viên tiềm năng. */
export interface StudentEnrollmentFlag {
  studentId: string
  prospect: boolean
  /** đang có ghi danh ACTIVE */
  learning: boolean
}

export function listStudentEnrollmentFlags(): Promise<StudentEnrollmentFlag[]> {
  return api<StudentEnrollmentFlag[]>('/students/enrollment-flags')
}

export function listOfferings(): Promise<Offering[]> {
  return api<Offering[]>('/offerings')
}

export function listPublicOfferings(): Promise<PublicOfferingsResponse> {
  return api<PublicOfferingsResponse>('/public/offerings', { auth: false })
}

export function getPaymentInstructions(): Promise<PaymentInstructions> {
  return api<PaymentInstructions>('/offerings/payment-instructions')
}

/** 409 SELF_ENROLLMENT_PENDING_EXISTS, 422 PACKAGE_NOT_OPEN. */
export function createSelfEnrollment(packageId: string, months?: number): Promise<EnrollmentDto> {
  return api<EnrollmentDto>('/me/enrollments', {
    method: 'POST',
    body: months && months > 1 ? { packageId, months } : { packageId },
  })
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

export function listConsultations(
  status?: ConsultationStatus,
  studentId?: string,
): Promise<ConsultationRequest[]> {
  const query = new URLSearchParams()
  if (status) query.set('status', status)
  if (studentId) query.set('studentId', studentId)
  const qs = query.toString()
  return api<ConsultationRequest[]>(`/consultation-requests${qs ? `?${qs}` : ''}`)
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

/** Tóm tắt giáo viên phụ trách hiện tại của học viên đang đăng nhập (STU-005, FR-S32). */
export interface MyTeacher {
  teacherId: string
  fullName: string
  bio?: string | null
  specialties: string[]
}

/** Chưa có giáo viên phụ trách thì backend trả 404; trả về null thay vì lỗi. */
export async function fetchMyTeacher(): Promise<MyTeacher | null> {
  try {
    return await api<MyTeacher>('/me/teacher')
  } catch (err) {
    if (err instanceof ApiError && err.status === 404) return null
    throw err
  }
}
