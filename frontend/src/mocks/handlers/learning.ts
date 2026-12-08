import { http, HttpResponse } from 'msw'
import type {
  ProficiencyDto,
  AssessmentItem,
  GoalItem,
  LearningPathDto,
  RevisionItem,
  DiagnosisSnapshot,
  DraftDto,
  DraftListItem,
  DraftState,
  PathSpecInput,
} from '@/lib/api/learning'
import { preliminaryFor } from './tests-taking'

let mockProficiencies: Record<string, ProficiencyDto> = {
  'user-student-1': {
    current: {
      id: 'assess-1',
      studentId: 'user-student-1',
      assessedBy: 'user-teacher-1',
      assessedAt: '2026-10-05T09:00:00Z',
      type: 'PLACEMENT',
      listening: 'B1',
      speaking: 'A2',
      reading: 'B1',
      writing: 'A2',
      grammarVocab: 'B1',
      notes: 'Nghe đọc tốt, phản xạ nói còn e dè, cần củng cố thì quá khứ và mở rộng từ vựng.',
    },
    history: [],
    needsConsulting: false,
  },
}

let mockGoals: Record<string, GoalItem[]> = {
  'user-student-1': [
    {
      id: 'goal-1',
      studentId: 'user-student-1',
      type: 'IELTS',
      target: '6.5 Overall (Speaking 6.0)',
      deadline: '2026-12-31',
      status: 'ACTIVE',
      createdAt: '2026-10-05T09:30:00Z',
    },
  ],
}

let mockPaths: Record<string, LearningPathDto> = {
  'user-student-1': {
    id: 'lp-1',
    studentId: 'user-student-1',
    title: 'Lộ trình IELTS 6.5 Cá nhân hóa',
    status: 'ACTIVE',
    source: 'TEACHER',
    completionPercent: 35,
    milestones: [
      {
        id: 'ms-1',
        position: 1,
        title: 'Chặng 1: Nền tảng phát âm & Phản xạ cơ bản',
        targetDate: '2026-10-31',
        topics: [
          {
            id: 'top-1',
            position: 1,
            title: '44 âm IPA Anh-Mỹ & Nối âm cơ bản',
            objective: 'Chuẩn hóa phát âm và nhận diện âm gió',
            status: 'DONE',
          },
          {
            id: 'top-2',
            position: 2,
            title: 'IELTS Speaking Part 1 - Hometown & Work/Study',
            objective: 'Trả lời tự nhiên từ 3-4 câu với cấu trúc mở rộng',
            status: 'DONE',
          },
          {
            id: 'top-3',
            position: 3,
            title: 'IELTS Speaking Part 1 - Hobbies & Daily Routine',
            objective: 'Sử dụng thì hiện tại hoàn thành và từ nối',
            status: 'PLANNED',
          },
        ],
      },
      {
        id: 'ms-2',
        position: 2,
        title: 'Chặng 2: Nâng cao Speaking Part 2 & Writing Task 1',
        targetDate: '2026-11-30',
        topics: [
          {
            id: 'top-4',
            position: 1,
            title: 'Speaking Part 2 - Kỹ thuật Mindmap 1 phút chuẩn bị',
            objective: 'Duy trì nói liên tục 2 phút không vấp',
            status: 'PLANNED',
          },
          {
            id: 'top-5',
            position: 2,
            title: 'Writing Task 1 - Line Graph & Bar Chart overview',
            objective: 'Viết báo cáo chuẩn bố cục 150 từ',
            status: 'PLANNED',
          },
        ],
      },
    ],
  },
}

let mockRevisions: Record<string, RevisionItem[]> = {
  'lp-1': [
    {
      id: 'rev-1',
      changedBy: 'user-teacher-1',
      reason: 'Thiết lập lộ trình ban đầu sau buổi đánh giá đầu vào',
      summary: 'Khởi tạo 2 chặng học với 5 chủ đề',
      changedAt: '2026-10-05T10:00:00Z',
    },
  ],
}

// ---------------------------------------------------------------------------
// 003 — bản nháp lộ trình sinh theo luật (contracts/rest-api.md của 003)
// ---------------------------------------------------------------------------

const problem = (
  status: number,
  code: string,
  detail: string,
  errors?: { field: string; message: string }[],
) => HttpResponse.json({ status, code, detail, ...(errors ? { errors } : {}) }, { status })

/** Học viên (kể cả chính chủ) không thấy bản nháp: mọi endpoint nháp trả 404 (FR-P10). */
const STUDENT_IDS = new Set(['user-student-1', '00000000-0000-0000-0000-000000000003'])

function isStudentCaller(request: Request): boolean {
  const id = request.headers.get('Authorization')?.replace('Bearer mock-token-', '')
  return id !== undefined && STUDENT_IDS.has(id)
}

const sampleDiagnosis: DiagnosisSnapshot = {
  attemptId: 'att-placement-1',
  submittedAt: '2026-11-28T03:00:00Z',
  overallCefr: 'A2',
  skills: [
    { skill: 'LISTENING', cefr: 'A1', earned: 3, max: 6 },
    { skill: 'READING', cefr: 'A2', earned: 7, max: 10 },
    { skill: 'WRITING', cefr: 'A2', earned: 6, max: 10 },
    { skill: 'GRAMMAR_VOCAB', cefr: 'B1', earned: 14, max: 18 },
  ],
  notAssessed: ['SPEAKING'],
  knowledge: [
    { knowledge: 'GRAMMAR', earned: 3, max: 8 },
    { knowledge: 'VOCAB', earned: 9, max: 12 },
    { knowledge: 'COMPREHENSION', earned: 10, max: 14 },
  ],
  weakTopics: [
    { topicId: 'topic-present-perfect', name: 'Hiện tại hoàn thành', wrong: 3, total: 4 },
    { topicId: 'topic-time-prepositions', name: 'Giới từ chỉ thời gian', wrong: 2, total: 3 },
  ],
  vocabLevel: 'A2',
  unknownWords: [
    { word: 'family', level: 'A1' },
    { word: 'borrow', level: 'A2' },
    { word: 'journey', level: 'A2' },
    { word: 'available', level: 'B1' },
    { word: 'reluctant', level: 'B2' },
  ],
}

let mockSeq = 0
const nextId = (prefix: string) => `${prefix}-${Date.now()}-${++mockSeq}`

const WEAK_OBJECTIVE = 'ôn và luyện đến khi làm đúng ổn định'

/** Nháp mẫu 3 chặng theo luật sinh (data-model.md của 003). */
function sampleDraft(studentId: string, generatedBy: string | null): DraftDto {
  const topic = (position: number, title: string, objective: string | null) => ({
    id: nextId('dtop'),
    position,
    title,
    objective,
    status: 'PLANNED' as const,
  })
  return {
    id: nextId('draft'),
    studentId,
    title: 'Lộ trình A2 → B1',
    version: 0,
    generatedAt: new Date().toISOString(),
    generatedBy,
    sourceAttemptId: sampleDiagnosis.attemptId,
    diagnosis: structuredClone(sampleDiagnosis),
    milestones: [
      {
        id: nextId('dms'),
        position: 0,
        title: 'Khắc phục chủ đề yếu',
        targetDate: null,
        topics: [
          topic(0, 'Hiện tại hoàn thành', `Sai 3/4 câu ở test đầu vào; ${WEAK_OBJECTIVE}`),
          topic(1, 'Giới từ chỉ thời gian', `Sai 2/3 câu ở test đầu vào; ${WEAK_OBJECTIVE}`),
        ],
      },
      {
        id: nextId('dms'),
        position: 1,
        title: 'Từ vựng mức B1',
        targetDate: null,
        topics: [
          topic(0, 'Từ vựng A1', 'Từ cần học: family'),
          topic(1, 'Từ vựng A2', 'Từ cần học: borrow, journey'),
          topic(2, 'Từ vựng B1', 'Từ cần học: available'),
        ],
      },
      {
        id: nextId('dms'),
        position: 2,
        title: 'Nâng kỹ năng lên B1',
        targetDate: null,
        topics: [
          // FR-P06: kỹ năng dưới mức mục tiêu (mức tăng dần rồi thứ tự enum), kỹ năng chưa đánh
          // giá, rồi loại kiến thức dưới ngưỡng ở cuối; luật không đặt mục tiêu cho các mục này
          topic(0, 'Nghe: A1 → B1', null),
          topic(1, 'Đọc: A2 → B1', null),
          topic(2, 'Viết: A2 → B1', null),
          topic(3, 'Đánh giá kỹ năng Nói trong buổi học đầu', null),
          topic(4, 'Củng cố Ngữ pháp', null),
        ],
      },
    ],
  }
}

/** Lượt test đầu vào đã chấm xong gần nhất theo học viên; không có → không sinh lại được. */
const initialLatestPlacement: Record<string, DraftState['latestPlacement']> = {
  'user-student-1': {
    attemptId: sampleDiagnosis.attemptId,
    submittedAt: sampleDiagnosis.submittedAt,
  },
}
const mockLatestPlacement: Record<string, DraftState['latestPlacement']> =
  structuredClone(initialLatestPlacement)

const mockDrafts: Record<string, DraftDto> = {
  'user-student-1': sampleDraft('user-student-1', null),
}

const mockArchived: Record<string, LearningPathDto[]> = {}

const initialPaths = structuredClone(mockPaths)
const initialRevisions = structuredClone(mockRevisions)

/** Đưa dữ liệu nháp/lộ trình/lịch sử mẫu về ban đầu (dùng giữa các test Vitest; review-U1 F10). */
export function resetPathDraftMock() {
  for (const key of Object.keys(mockDrafts)) delete mockDrafts[key]
  for (const key of Object.keys(mockArchived)) delete mockArchived[key]
  for (const key of Object.keys(mockLatestPlacement)) delete mockLatestPlacement[key]
  Object.assign(mockLatestPlacement, structuredClone(initialLatestPlacement))
  mockDrafts['user-student-1'] = sampleDraft('user-student-1', null)
  mockPaths = structuredClone(initialPaths)
  mockRevisions = structuredClone(initialRevisions)
}

/**
 * Dựng tình huống cho test: học viên `studentId` (chưa có lộ trình đang dùng) có/không có kết quả
 * test đầu vào và bản nháp. Gọi sau `resetPathDraftMock()`.
 */
export function seedPathDraftMock(
  studentId: string,
  options: { placement: boolean; draft: boolean },
) {
  if (options.placement) {
    mockLatestPlacement[studentId] = {
      attemptId: sampleDiagnosis.attemptId,
      submittedAt: sampleDiagnosis.submittedAt,
    }
  } else {
    delete mockLatestPlacement[studentId]
  }
  if (options.draft) mockDrafts[studentId] = sampleDraft(studentId, null)
  else delete mockDrafts[studentId]
}

function findDraft(pathId: string): DraftDto | undefined {
  return Object.values(mockDrafts).find((d) => d.id === pathId)
}

function applySpec(draft: DraftDto, spec: PathSpecInput) {
  draft.title = spec.title
  draft.milestones = (spec.milestones ?? []).map((m, mIdx) => ({
    id: m.id ?? nextId('dms'),
    position: mIdx,
    title: m.title,
    targetDate: m.targetDate ?? null,
    topics: (m.topics ?? []).map((t, tIdx) => ({
      id: t.id ?? nextId('dtop'),
      position: tIdx,
      title: t.title,
      objective: t.objective ?? null,
      status: 'PLANNED' as const,
    })),
  }))
}

/** dd/MM/yyyy theo giờ Việt Nam, như lý do duyệt mặc định của backend (T027). */
const vnDate = (iso: string) =>
  new Intl.DateTimeFormat('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    timeZone: 'Asia/Ho_Chi_Minh',
  }).format(new Date(iso))

const draftNotFound = () => problem(404, 'NOT_FOUND', 'Không tìm thấy dữ liệu')
const versionConflict = () =>
  problem(409, 'CONCURRENT_MODIFICATION', 'Dữ liệu vừa được người khác thay đổi, vui lòng tải lại')

const pathDraftHandlers = [
  http.get('*/api/v1/students/:id/path-draft', ({ params, request }) => {
    if (isStudentCaller(request)) return draftNotFound()
    const id = params.id as string
    const state: DraftState = {
      draft: mockDrafts[id] ?? null,
      latestPlacement: mockLatestPlacement[id] ?? null,
      hasActivePath: Boolean(mockPaths[id]),
    }
    return HttpResponse.json(state)
  }),

  http.post('*/api/v1/students/:id/path-draft', async ({ params, request }) => {
    if (isStudentCaller(request)) return draftNotFound()
    const id = params.id as string
    const body = (await request.json()) as { replace?: boolean }
    if (!mockLatestPlacement[id]) {
      return problem(
        422,
        'NO_PLACEMENT_RESULT',
        'Học viên chưa có kết quả test đầu vào đã chấm xong',
      )
    }
    if (mockDrafts[id] && !body.replace) {
      return problem(
        409,
        'PATH_DRAFT_EXISTS',
        'Học viên đang có bản nháp lộ trình; xác nhận để thay bản nháp',
      )
    }
    const draft = sampleDraft(id, 'user-teacher-1')
    mockDrafts[id] = draft
    return HttpResponse.json(draft, { status: 201 })
  }),

  http.put('*/api/v1/path-drafts/:pathId', async ({ params, request }) => {
    if (isStudentCaller(request)) return draftNotFound()
    const draft = findDraft(params.pathId as string)
    if (!draft) return draftNotFound()
    const body = (await request.json()) as { spec: PathSpecInput; version: number }
    if (body.version !== draft.version) return versionConflict()
    if (!body.spec?.title?.trim()) {
      return problem(400, 'VALIDATION_FAILED', 'Dữ liệu không hợp lệ', [
        { field: 'title', message: 'Không được để trống' },
      ])
    }
    applySpec(draft, body.spec)
    draft.version += 1
    return HttpResponse.json(draft)
  }),

  http.post('*/api/v1/path-drafts/:pathId/approve', async ({ params, request }) => {
    if (isStudentCaller(request)) return draftNotFound()
    const draft = findDraft(params.pathId as string)
    if (!draft) return draftNotFound()
    const body = (await request.json()) as { version: number; reason?: string }
    if (body.version !== draft.version) return versionConflict()
    if (draft.milestones.length === 0) {
      return problem(422, 'PATH_DRAFT_EMPTY', 'Bản nháp chưa có chặng nào, chưa thể duyệt')
    }
    const old = mockPaths[draft.studentId]
    if (old && !body.reason?.trim()) {
      return problem(400, 'VALIDATION_FAILED', 'Dữ liệu không hợp lệ', [
        { field: 'reason', message: 'Cần ghi lý do thay lộ trình đang dùng' },
      ])
    }
    const now = new Date().toISOString()
    if (old) {
      mockArchived[draft.studentId] = [
        { ...old, status: 'ARCHIVED', archivedAt: now },
        ...(mockArchived[draft.studentId] ?? []),
      ]
    }
    const approved: LearningPathDto = {
      id: draft.id,
      studentId: draft.studentId,
      title: draft.title,
      status: 'ACTIVE',
      completionPercent: 0,
      milestones: draft.milestones,
      version: draft.version + 1,
      source: 'PLACEMENT',
      sourceSubmittedAt: draft.diagnosis.submittedAt,
      approvedAt: now,
      approvedBy: 'user-teacher-1',
      archivedAt: null,
    }
    mockPaths[draft.studentId] = approved
    delete mockDrafts[draft.studentId]
    mockRevisions[approved.id] = [
      {
        id: nextId('rev'),
        changedBy: 'user-teacher-1',
        reason:
          body.reason?.trim() ||
          `Duyệt lộ trình lập từ test đầu vào ngày ${vnDate(draft.diagnosis.submittedAt)}`,
        summary:
          'Duyệt bản nháp từ test đầu vào' + (old ? `; lưu trữ lộ trình "${old.title}"` : ''),
        changedAt: now,
      },
    ]
    return HttpResponse.json(approved)
  }),

  http.delete('*/api/v1/path-drafts/:pathId', ({ params, request }) => {
    if (isStudentCaller(request)) return draftNotFound()
    const draft = findDraft(params.pathId as string)
    if (!draft) return draftNotFound()
    const version = Number(new URL(request.url).searchParams.get('version'))
    if (version !== draft.version) return versionConflict()
    delete mockDrafts[draft.studentId]
    return new HttpResponse(null, { status: 204 })
  }),

  http.get('*/api/v1/path-drafts', ({ request }) => {
    if (isStudentCaller(request)) {
      return problem(403, 'FORBIDDEN', 'Bạn không có quyền thực hiện thao tác này')
    }
    const list: DraftListItem[] = Object.values(mockDrafts).map((d) => ({
      studentId: d.studentId,
      pathId: d.id,
      generatedAt: d.generatedAt,
    }))
    return HttpResponse.json(list)
  }),

  http.get('*/api/v1/students/:id/learning-paths/archived', ({ params }) =>
    HttpResponse.json(mockArchived[params.id as string] ?? []),
  ),
]

export const learningHandlers = [
  http.get('*/api/v1/students/:id/proficiency', ({ params }) => {
    const prof = mockProficiencies[params.id as string] || {
      current: null,
      history: [],
      needsConsulting: true,
    }
    // 002 U6: khối "trình độ sơ bộ (test thử)" lấy từ mock tests-taking
    return HttpResponse.json({ ...prof, preliminary: preliminaryFor(params.id as string) })
  }),

  http.post('*/api/v1/students/:id/assessments', async ({ params, request }) => {
    const body = (await request.json()) as any
    const newAssess: AssessmentItem = {
      id: `assess-${Date.now()}`,
      studentId: params.id as string,
      assessedBy: 'user-teacher-1',
      assessedAt: new Date().toISOString(),
      type: body.type,
      listening: body.listening,
      speaking: body.speaking,
      reading: body.reading,
      writing: body.writing,
      grammarVocab: body.grammarVocab,
      notes: body.notes,
    }

    const currentProf = mockProficiencies[params.id as string] || {
      history: [],
      needsConsulting: false,
    }
    if (currentProf.current) {
      currentProf.history.unshift(currentProf.current)
    }
    currentProf.current = newAssess
    currentProf.needsConsulting = false
    mockProficiencies[params.id as string] = currentProf

    return HttpResponse.json(newAssess, { status: 201 })
  }),

  http.get('*/api/v1/students/:id/goals', ({ params }) => {
    const list = mockGoals[params.id as string] || []
    return HttpResponse.json(list)
  }),

  http.post('*/api/v1/students/:id/goals', async ({ params, request }) => {
    const body = (await request.json()) as any
    const newGoal: GoalItem = {
      id: `goal-${Date.now()}`,
      studentId: params.id as string,
      type: body.type,
      target: body.target,
      deadline: body.deadline,
      status: 'ACTIVE',
      createdAt: new Date().toISOString(),
    }
    const list = mockGoals[params.id as string] || []
    list.unshift(newGoal)
    mockGoals[params.id as string] = list
    return HttpResponse.json(newGoal, { status: 201 })
  }),

  http.put('*/api/v1/students/:id/goals/:goalId', async ({ params, request }) => {
    const body = (await request.json()) as any
    const list = mockGoals[params.id as string] || []
    const g = list.find((item) => item.id === params.goalId)
    if (!g) return new HttpResponse(null, { status: 404 })
    if (body.status) g.status = body.status
    if (body.deadline) g.deadline = body.deadline
    return HttpResponse.json(g)
  }),

  http.get('*/api/v1/students/:id/learning-path', ({ params }) => {
    const p = mockPaths[params.id as string]
    if (!p) return new HttpResponse(null, { status: 404 })
    return HttpResponse.json(p)
  }),

  http.post('*/api/v1/students/:id/learning-path', async ({ params, request }) => {
    const body = (await request.json()) as any
    const newPath: LearningPathDto = {
      id: `lp-${Date.now()}`,
      studentId: params.id as string,
      title: body.title,
      status: 'ACTIVE',
      completionPercent: 0,
      milestones: (body.milestones || []).map((m: any, mIdx: number) => ({
        id: `ms-${Date.now()}-${mIdx}`,
        position: mIdx + 1,
        title: m.title,
        targetDate: m.targetDate,
        topics: (m.topics || []).map((t: any, tIdx: number) => ({
          id: `top-${Date.now()}-${tIdx}`,
          position: tIdx + 1,
          title: t.title,
          objective: t.objective,
          status: 'PLANNED',
        })),
      })),
    }
    mockPaths[params.id as string] = newPath
    return HttpResponse.json(newPath, { status: 201 })
  }),

  http.put('*/api/v1/learning-paths/:id', async ({ params, request }) => {
    const body = (await request.json()) as any
    let targetStudentId = 'user-student-1'
    for (const [sId, path] of Object.entries(mockPaths)) {
      if (path.id === params.id) {
        targetStudentId = sId
        break
      }
    }
    const path = mockPaths[targetStudentId]
    if (!path) return new HttpResponse(null, { status: 404 })

    path.title = body.title
    path.milestones = (body.milestones || []).map((m: any, mIdx: number) => ({
      id: m.id || `ms-${Date.now()}-${mIdx}`,
      position: mIdx + 1,
      title: m.title,
      targetDate: m.targetDate,
      topics: (m.topics || []).map((t: any, tIdx: number) => ({
        id: t.id || `top-${Date.now()}-${tIdx}`,
        position: tIdx + 1,
        title: t.title,
        objective: t.objective,
        status: t.status || 'PLANNED',
      })),
    }))

    const revs = mockRevisions[path.id] || []
    revs.unshift({
      id: `rev-${Date.now()}`,
      changedBy: 'user-teacher-1',
      reason: body.reason,
      summary: `Cập nhật ${path.milestones.length} chặng học`,
      changedAt: new Date().toISOString(),
    })
    mockRevisions[path.id] = revs

    return HttpResponse.json(path)
  }),

  http.get('*/api/v1/learning-paths/:id/revisions', ({ params }) => {
    // bản nháp không có lịch sử (003 NFR-REL-05)
    if (findDraft(params.id as string)) return draftNotFound()
    const revs = mockRevisions[params.id as string] || []
    return HttpResponse.json(revs)
  }),

  ...pathDraftHandlers,
]
