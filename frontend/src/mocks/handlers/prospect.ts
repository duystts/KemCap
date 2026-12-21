import { http, HttpResponse, type RequestHandler } from 'msw'
import type {
  ConsultationRequest,
  ConsultationStatus,
  CreateConsultationRequest,
  EnrollmentDto,
  Offering,
  PaymentInstructions,
  PreliminaryProficiency,
  StudentStatus,
} from '@/lib/api/types'

const API = '*/api/v1'

const problem = (status: number, code: string, detail: string) =>
  HttpResponse.json({ status, code, detail }, { status })

/** Học viên tiềm năng của mock (trùng id học viên demo của tests-taking.ts). */
export const PROSPECT_ID = 'user-student-1'
/** Học viên đã gửi tư vấn và đã làm test thử (để trang tư vấn của giáo vụ có kết quả sơ bộ). */
export const TESTED_STUDENT_ID = 'user-prospect-tested'
const ADMIN_ID = 'user-admin-1'

export const PAYMENT_INSTRUCTIONS =
  'Chuyển khoản tới tài khoản 0123456789, Ngân hàng ABC. Nội dung: email đăng ký của bạn.'

export const MOCK_OFFERINGS: Offering[] = [
  {
    packageId: 'pkg-ielts-24',
    courseName: 'IELTS',
    packageName: 'IELTS 24 buổi × 60 phút, 90 ngày',
    sessions: 24,
    sessionMinutes: 60,
    validityDays: 90,
    priceVnd: 7_200_000,
  },
  {
    packageId: 'pkg-talk-12',
    courseName: 'Giao tiếp',
    packageName: 'Giao tiếp 12 buổi × 45 phút, 90 ngày',
    sessions: 12,
    sessionMinutes: 45,
    validityDays: 90,
    priceVnd: 3_000_000,
  },
]

const PRELIMINARY: PreliminaryProficiency = {
  attemptId: 'attempt-prospect-tested',
  submittedAt: '2026-11-20T03:00:00Z',
  skills: [
    { skill: 'LISTENING', cefr: 'A2', pending: false },
    { skill: 'READING', cefr: 'B1', pending: false },
    { skill: 'GRAMMAR_VOCAB', cefr: 'A2', pending: false },
  ],
  weakTopics: [{ topicId: 'topic-prep', name: 'Giới từ', wrong: 3, total: 4 }],
  vocabLevel: 'A2',
}

interface State {
  enrollments: EnrollmentDto[]
  consultations: ConsultationRequest[]
  seq: number
}

let state: State

function seedConsultations(): ConsultationRequest[] {
  return [
    {
      id: 'consult-1',
      studentId: TESTED_STUDENT_ID,
      studentName: 'Phạm Minh Anh',
      studentEmail: 'minhanh@example.com',
      phone: '0901 234 567',
      preferredTime: 'Tối thứ 3, thứ 5',
      note: 'Muốn thi IELTS 6.5 trong 6 tháng',
      status: 'NEW',
      handledBy: null,
      handledAt: null,
      handlerNote: null,
      createdAt: '2026-11-21T02:00:00Z',
    },
    {
      id: 'consult-2',
      studentId: 'user-prospect-untested',
      studentName: 'Lê Hoàng Nam',
      studentEmail: 'hoangnam@example.com',
      phone: '0988 765 432',
      preferredTime: null,
      note: null,
      status: 'CONTACTED',
      handledBy: ADMIN_ID,
      handledAt: '2026-11-22T08:00:00Z',
      handlerNote: 'Đã gọi, hẹn gọi lại cuối tuần',
      createdAt: '2026-11-20T09:00:00Z',
    },
    {
      id: 'consult-3',
      studentId: 'user-prospect-closed',
      studentName: 'Trần Thu Hà',
      studentEmail: 'thuha@example.com',
      phone: '0912 000 111',
      preferredTime: 'Sáng',
      note: null,
      status: 'CLOSED',
      handledBy: ADMIN_ID,
      handledAt: '2026-11-19T08:00:00Z',
      handlerNote: 'Đã đăng ký gói Giao tiếp',
      createdAt: '2026-11-18T09:00:00Z',
    },
  ]
}

function seedEnrollments(): EnrollmentDto[] {
  return [
    {
      id: 'enr-self-waiting',
      studentId: 'user-prospect-waiting',
      teacherId: null,
      packageId: 'pkg-talk-12',
      sessionsTotal: 12,
      sessionsReserved: 0,
      sessionsConsumed: 0,
      sessionsRemaining: 12,
      sessionMinutes: 45,
      priceVnd: 3_000_000,
      activatedAt: null,
      expiresAt: null,
      status: 'PENDING_PAYMENT',
      source: 'SELF',
      version: 0,
    },
  ]
}

/** Đưa mock về trạng thái ban đầu (gọi trong `beforeEach` của test). */
export function resetProspectMock() {
  state = { enrollments: seedEnrollments(), consultations: seedConsultations(), seq: 1 }
}
resetProspectMock()

function pendingSelfOf(studentId: string) {
  return state.enrollments.find(
    (e) => e.studentId === studentId && e.source === 'SELF' && e.status === 'PENDING_PAYMENT',
  )
}

const isOpen = (s: ConsultationStatus) => s === 'NEW' || s === 'CONTACTED'

/**
 * Mock gói mở bán, tự ghi danh, tư vấn (002, U7). Người gọi luôn là {@link PROSPECT_ID}. Ở bộ mock
 * dev, `GET /me/student-status` của auth-signup.ts đứng trước nên vẫn trả `prospect: false`; test
 * của U7 dựng server chỉ với handler này.
 */
export const prospectHandlers: RequestHandler[] = [
  http.get(`${API}/me/student-status`, () => {
    const pending = pendingSelfOf(PROSPECT_ID)
    return HttpResponse.json<StudentStatus>({
      prospect: true,
      pendingSelfEnrollmentId: pending?.id ?? null,
      pendingPackageName:
        MOCK_OFFERINGS.find((o) => o.packageId === pending?.packageId)?.packageName ?? null,
    })
  }),

  http.get(`${API}/offerings`, () => HttpResponse.json<Offering[]>(MOCK_OFFERINGS)),

  http.get(`${API}/offerings/payment-instructions`, () =>
    HttpResponse.json<PaymentInstructions>({ text: PAYMENT_INSTRUCTIONS }),
  ),

  http.post(`${API}/me/enrollments`, async ({ request }) => {
    const { packageId, months } = (await request.json()) as {
      packageId?: string
      months?: number
    }
    const offering = MOCK_OFFERINGS.find((o) => o.packageId === packageId)
    if (!offering) {
      return problem(422, 'PACKAGE_NOT_OPEN', 'Gói học không mở cho tự đăng ký')
    }
    if (pendingSelfOf(PROSPECT_ID)) {
      return problem(409, 'SELF_ENROLLMENT_PENDING_EXISTS', 'Bạn đã có một gói đang chờ thanh toán')
    }
    const effectiveMonths = months ?? 1
    let sessions = offering.sessions
    let priceVnd = offering.priceVnd
    if (effectiveMonths !== 1) {
      const tier = offering.discountTiers?.find((t) => t.months === effectiveMonths)
      if (!tier) {
        return problem(
          400,
          'VALIDATION_FAILED',
          `Gói học không có mức ưu đãi cho ${effectiveMonths} tháng`,
        )
      }
      sessions = tier.sessions
      priceVnd = tier.finalPriceVnd
    }
    const enrollment: EnrollmentDto = {
      id: `enr-self-${state.seq++}`,
      studentId: PROSPECT_ID,
      teacherId: null,
      packageId: offering.packageId,
      sessionsTotal: sessions,
      sessionsReserved: 0,
      sessionsConsumed: 0,
      sessionsRemaining: sessions,
      sessionMinutes: offering.sessionMinutes,
      priceVnd,
      activatedAt: null,
      expiresAt: null,
      status: 'PENDING_PAYMENT',
      source: 'SELF',
      durationMonths: effectiveMonths,
      version: 0,
    }
    state.enrollments.push(enrollment)
    return HttpResponse.json(enrollment, { status: 201 })
  }),

  http.post(`${API}/me/enrollments/:id/cancel`, ({ params }) => {
    const enrollment = state.enrollments.find(
      (e) => e.id === params.id && e.studentId === PROSPECT_ID,
    )
    if (!enrollment) return problem(404, 'NOT_FOUND', 'Không tìm thấy dữ liệu')
    if (enrollment.source !== 'SELF' || enrollment.status !== 'PENDING_PAYMENT') {
      return problem(
        409,
        'ENROLLMENT_NOT_CANCELLABLE',
        'Gói đã có thanh toán hoặc không phải gói bạn tự đăng ký; vui lòng liên hệ giáo vụ để hủy',
      )
    }
    enrollment.status = 'CANCELLED'
    return HttpResponse.json(enrollment)
  }),

  http.get(`${API}/enrollments/:id`, ({ params }) => {
    const enrollment = state.enrollments.find((e) => e.id === params.id)
    return enrollment ? HttpResponse.json(enrollment) : undefined
  }),

  http.get(`${API}/enrollments`, ({ request }) => {
    const url = new URL(request.url)
    const source = url.searchParams.get('source')
    if (!source && !url.searchParams.has('teacherMissing')) return undefined
    const teacherMissing = url.searchParams.get('teacherMissing') === 'true'
    return HttpResponse.json(
      state.enrollments.filter(
        (e) =>
          (!source || e.source === source) &&
          (!teacherMissing || e.teacherId === null) &&
          e.status !== 'CANCELLED',
      ),
    )
  }),

  http.post(`${API}/consultation-requests`, async ({ request }) => {
    const body = (await request.json()) as CreateConsultationRequest
    if (!body.phone?.trim()) {
      return HttpResponse.json(
        {
          status: 400,
          code: 'VALIDATION_FAILED',
          detail: 'Dữ liệu không hợp lệ',
          errors: [{ field: 'phone', message: 'Cần nhập số điện thoại' }],
        },
        { status: 400 },
      )
    }
    if (state.consultations.some((c) => c.studentId === PROSPECT_ID && isOpen(c.status))) {
      return problem(409, 'CONSULTATION_OPEN_EXISTS', 'Bạn đã có một yêu cầu tư vấn đang xử lý')
    }
    const created: ConsultationRequest = {
      id: `consult-new-${state.seq++}`,
      studentId: PROSPECT_ID,
      phone: body.phone.trim(),
      preferredTime: body.preferredTime?.trim() || null,
      note: body.note?.trim() || null,
      status: 'NEW',
      handledBy: null,
      handledAt: null,
      handlerNote: null,
      createdAt: new Date().toISOString(),
    }
    state.consultations.push({
      ...created,
      studentName: 'Học viên mock',
      studentEmail: 'student@demo.local',
    })
    return HttpResponse.json(created, { status: 201 })
  }),

  http.get(`${API}/me/consultation-requests`, () =>
    HttpResponse.json(
      state.consultations
        .filter((c) => c.studentId === PROSPECT_ID)
        .map(({ studentName: _n, studentEmail: _e, handlerNote: _h, ...mine }) => mine)
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt)),
    ),
  ),

  http.get(`${API}/consultation-requests`, ({ request }) => {
    const params = new URL(request.url).searchParams
    const status = params.get('status')
    const studentId = params.get('studentId')
    return HttpResponse.json(
      state.consultations
        .filter(
          (c) => (!status || c.status === status) && (!studentId || c.studentId === studentId),
        )
        .sort((a, b) => a.createdAt.localeCompare(b.createdAt)),
    )
  }),

  http.patch(`${API}/consultation-requests/:id`, async ({ params, request }) => {
    const body = (await request.json()) as { status: ConsultationStatus; handlerNote?: string }
    const item = state.consultations.find((c) => c.id === params.id)
    if (!item) return problem(404, 'NOT_FOUND', 'Không tìm thấy dữ liệu')
    const allowed =
      (item.status === 'NEW' && (body.status === 'CONTACTED' || body.status === 'CLOSED')) ||
      (item.status === 'CONTACTED' && body.status === 'CLOSED')
    if (!allowed) {
      return problem(
        409,
        'INVALID_STATE_TRANSITION',
        'Thao tác không hợp lệ với trạng thái hiện tại',
      )
    }
    item.status = body.status
    // nối thêm ghi chú kèm mốc thời gian như backend (review U7 F7)
    if (body.handlerNote?.trim()) {
      const entry = `[${new Date().toLocaleString('vi-VN')}] ${body.handlerNote.trim()}`
      item.handlerNote = item.handlerNote ? `${item.handlerNote}\n${entry}` : entry
    }
    item.handledBy = ADMIN_ID
    item.handledAt = new Date().toISOString()
    return HttpResponse.json(item)
  }),

  // kết quả test sơ bộ cạnh yêu cầu tư vấn (bộ mock dev dùng bản của tests-taking.ts đứng trước)
  http.get(`${API}/students/:id/proficiency`, ({ params }) =>
    HttpResponse.json({
      current: null,
      history: [],
      needsConsulting: true,
      preliminary: params.id === TESTED_STUDENT_ID ? PRELIMINARY : null,
    }),
  ),
]
