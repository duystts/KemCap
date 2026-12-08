import { http, HttpResponse, type RequestHandler } from 'msw'
import type {
  AttemptView,
  CreateTestAssignment,
  ProgressTestResult,
  TestAssignment,
  TestPurpose,
} from '@/lib/api/types'
import { getMockAttempt, MOCK_PAPER, MOCK_STUDENT_ID, seedAttempt } from './tests-taking'

/**
 * Mock giao bài kiểm tra trong dạy học (002, U8) theo contracts/rest-api.md: tạo/danh sách/hủy lần
 * giao, bắt đầu lượt, `GET /me/test-assignments` và `testResults` của trang tiến bộ (FR-S25,
 * FR-S26). Lượt làm tạo ở đây dùng chung kho lượt của `tests-taking` để trang làm bài chạy được.
 */

const API = '*/api/v1'
const ADMIN_ID = 'user-admin-1'
const TEACHER_ID = 'user-teacher-1'
const NAMES: Record<string, string> = {
  [ADMIN_ID]: 'Giáo vụ Hà',
  [TEACHER_ID]: 'Nguyễn Thị Lan',
}

const problem = (status: number, code: string, detail: string, extra?: object) =>
  HttpResponse.json({ status, code, detail, ...extra }, { status })

function callerId(request: Request): string {
  return request.headers.get('Authorization')?.replace('Bearer mock-token-', '') ?? MOCK_STUDENT_ID
}

const isAdmin = (id: string) => id.startsWith('user-admin')

/** Bài giao được trong mock (bài đã xuất bản, mục đích Dạy học hoặc Cả hai). */
const TESTS: Record<string, { title: string; purpose: TestPurpose }> = {
  'test-unit3': { title: 'Kiểm tra Unit 3', purpose: 'TEACHING' },
  'test-tonghop': { title: 'Kiểm tra tổng hợp giữa khóa', purpose: 'BOTH' },
}

let assignments: TestAssignment[] = []
let seq = 0

const iso = (ms: number) => new Date(ms).toISOString()

function assignment(partial: Partial<TestAssignment> & { id: string }): TestAssignment {
  return {
    testId: 'test-unit3',
    testTitle: TESTS['test-unit3'].title,
    versionId: 'ver-u1',
    studentId: MOCK_STUDENT_ID,
    assignedBy: TEACHER_ID,
    assignedByName: NAMES[TEACHER_ID],
    dueAt: null,
    revealAnswers: false,
    cancelledAt: null,
    createdAt: iso(Date.now() - 86_400_000),
    attemptId: null,
    attemptStatus: null,
    submittedAt: null,
    late: false,
    score10: null,
    ...partial,
  }
}

/** Đặt lại dữ liệu mock (gọi trong `beforeEach` của test). */
export function resetTestsAssignmentMock() {
  seq = 0
  const now = Date.now()
  assignments = [
    assignment({
      id: 'asg-open',
      dueAt: iso(now + 3 * 86_400_000),
      revealAnswers: true,
      createdAt: iso(now - 3_600_000),
    }),
    assignment({
      id: 'asg-done',
      testId: 'test-tonghop',
      testTitle: TESTS['test-tonghop'].title,
      dueAt: iso(now - 5 * 86_400_000),
      createdAt: iso(now - 9 * 86_400_000),
      attemptId: 'att-asg-done',
      attemptStatus: 'COMPLETED',
      submittedAt: iso(now - 4 * 86_400_000),
      late: true,
      score10: 7.5,
    }),
  ]
}
resetTestsAssignmentMock()

/** Thêm/ghi đè một lần giao cho test; trả id. */
export function seedTestAssignment(partial: Partial<TestAssignment> & { id: string }): string {
  assignments = [assignment(partial), ...assignments.filter((a) => a.id !== partial.id)]
  return partial.id
}

/** Trạng thái lượt làm lấy từ kho của `tests-taking` khi có (lượt tạo trong phiên mock). */
function withAttempt(a: TestAssignment): TestAssignment {
  const attempt = a.attemptId ? getMockAttempt(a.attemptId) : undefined
  if (!attempt) return a
  const late = attempt.submittedAt != null && a.dueAt != null && attempt.submittedAt > a.dueAt
  return { ...a, attemptStatus: attempt.status, submittedAt: attempt.submittedAt, late }
}

function testResults(studentId: string): ProgressTestResult[] {
  return assignments
    .map(withAttempt)
    .filter((a) => a.studentId === studentId && a.attemptStatus === 'COMPLETED' && a.submittedAt)
    .sort((x, y) => (y.submittedAt ?? '').localeCompare(x.submittedAt ?? ''))
    .map((a) => ({
      assignmentId: a.id,
      title: a.testTitle,
      submittedAt: a.submittedAt!,
      score10: a.score10,
      late: a.late,
    }))
}

export const testsAssignmentHandlers: RequestHandler[] = [
  http.post(`${API}/test-assignments`, async ({ request }) => {
    const me = callerId(request)
    const body = (await request.json()) as CreateTestAssignment
    const test = TESTS[body.testId] ?? { title: 'Bài kiểm tra', purpose: 'TEACHING' as const }
    if (body.revealAnswers && test.purpose !== 'TEACHING') {
      return problem(422, 'REVEAL_NOT_ALLOWED', 'Chỉ bài mục đích Dạy học mới được cho xem đáp án')
    }
    const created = assignment({
      id: `asg-${++seq}`,
      testId: body.testId,
      testTitle: test.title,
      studentId: body.studentId,
      assignedBy: me,
      assignedByName: NAMES[me] ?? null,
      dueAt: body.dueAt ?? null,
      revealAnswers: body.revealAnswers,
      createdAt: new Date().toISOString(),
    })
    assignments = [created, ...assignments]
    return HttpResponse.json(created, { status: 201 })
  }),

  http.get(`${API}/test-assignments`, ({ request }) => {
    const studentId = new URL(request.url).searchParams.get('studentId')
    return HttpResponse.json(assignments.filter((a) => a.studentId === studentId).map(withAttempt))
  }),

  http.delete(`${API}/test-assignments/:id`, ({ params, request }) => {
    const me = callerId(request)
    const a = assignments.find((x) => x.id === params.id)
    if (!a || (!isAdmin(me) && a.assignedBy !== me)) {
      return problem(404, 'NOT_FOUND', 'Không tìm thấy dữ liệu')
    }
    if (a.attemptId) {
      return problem(
        409,
        'INVALID_STATE_TRANSITION',
        'Thao tác không hợp lệ với trạng thái hiện tại',
      )
    }
    a.cancelledAt ??= new Date().toISOString()
    return new HttpResponse(null, { status: 204 })
  }),

  http.post(`${API}/test-assignments/:id/attempts`, ({ params, request }) => {
    const me = callerId(request)
    const a = assignments.find((x) => x.id === params.id && x.studentId === me && !x.cancelledAt)
    if (!a) return problem(404, 'NOT_FOUND', 'Không tìm thấy dữ liệu')
    const existing = a.attemptId ? getMockAttempt(a.attemptId) : undefined
    if (existing && existing.status !== 'IN_PROGRESS') {
      return problem(409, 'ATTEMPT_CLOSED', 'Lượt làm bài đã nộp hoặc đã hết giờ', {
        attemptId: existing.id,
      })
    }
    const created = !existing
    const attemptId = existing?.id ?? `att-${a.id}`
    if (created) {
      seedAttempt({ id: attemptId, studentId: me, source: 'ASSIGNMENT' })
      a.attemptId = attemptId
      a.attemptStatus = 'IN_PROGRESS'
    }
    const stored = getMockAttempt(attemptId)!
    const view: AttemptView = {
      id: attemptId,
      source: 'ASSIGNMENT',
      status: 'IN_PROGRESS',
      startedAt: stored.startedAt,
      deadlineAt: stored.deadlineAt,
      serverNow: new Date().toISOString(),
      paper: { ...MOCK_PAPER, title: a.testTitle },
      answers: [],
      plays: [],
    }
    return HttpResponse.json(view, { status: created ? 201 : 200 })
  }),

  http.get(`${API}/me/test-assignments`, ({ request }) => {
    const me = callerId(request)
    return HttpResponse.json(
      assignments.filter((a) => a.studentId === me && !a.cancelledAt).map(withAttempt),
    )
  }),

  // Trang tiến bộ: phần của 001 (biểu đồ, nhận xét) để trống trong mock, thêm `testResults`
  http.get(`${API}/students/:id/progress`, ({ params }) =>
    HttpResponse.json({
      skillSeries: [],
      pathCompletion: null,
      recentReports: [],
      testResults: testResults(String(params.id)),
    }),
  ),
]
