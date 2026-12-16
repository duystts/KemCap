import { http, HttpResponse, type RequestHandler } from 'msw'
import type {
  AnswerInput,
  AudioUpload,
  Cefr,
  PaperView,
  PlacementSetting,
  PreviewScoreResult,
  TestDetail,
  TestDraft,
  TestDraftGroup,
  TestDraftQuestion,
  TestKnowledge,
  TestPurpose,
  TestSkill,
  TestTopic,
  ValidationIssue,
} from '@/lib/api/types'

/** Mock soạn bài, thư viện, âm thanh, cài đặt test đầu vào (002, U4) theo contracts/rest-api.md. */

const API = '*/api/v1'
const ADMIN_ID = '00000000-0000-0000-0000-000000000001'
const TEACHER_ID = '00000000-0000-0000-0000-000000000002'
const OWNER_NAMES: Record<string, string> = {
  [ADMIN_ID]: 'Giáo vụ Demo',
  [TEACHER_ID]: 'Nguyễn Thị Lan',
}

interface MockTest {
  detail: TestDetail
  draft: TestDraft | null
  current: TestDraft | null
}

const problem = (status: number, code: string, detail: string, extra?: object) =>
  HttpResponse.json({ status, code, detail, ...extra }, { status })

let seq = 100
const newId = (prefix: string) => `${prefix}-${++seq}`

function caller(request: Request): { id: string; role: 'ADMIN' | 'TEACHER' } {
  const token = request.headers.get('Authorization')?.replace('Bearer mock-token-', '')
  return token === TEACHER_ID
    ? { id: TEACHER_ID, role: 'TEACHER' }
    : { id: ADMIN_ID, role: 'ADMIN' }
}

/** Gán id cho mọi nhóm/câu/lựa chọn chưa có, như backend làm khi lưu. */
function withIds(draft: TestDraft): TestDraft {
  return {
    ...draft,
    groups: draft.groups.map((g) => ({
      ...g,
      id: g.id ?? newId('g'),
      questions: g.questions.map((q) => ({
        ...q,
        id: q.id ?? newId('q'),
        options: q.options.map((o) => ({ ...o, id: o.id ?? newId('o') })),
      })),
    })),
  }
}

function emptyDraft(): TestDraft {
  return {
    description: null,
    durationMinutes: null,
    cefrBands: [20, 40, 60, 75, 90],
    shuffleOptions: false,
    groups: [],
  }
}

/** Danh mục chủ đề mẫu (FR-S29); "Thì tương lai gần" đã ngừng dùng để thử trạng thái. */
function seedTopics(): TestTopic[] {
  return [
    { id: 'topic-to-be', name: 'Động từ to be', active: true },
    { id: 'topic-gioi-tu', name: 'Giới từ', active: true },
    { id: 'topic-htht', name: 'Hiện tại hoàn thành', active: true },
    { id: 'topic-qkd', name: 'Quá khứ đơn', active: true },
    { id: 'topic-dieu-kien', name: 'Câu điều kiện', active: true },
    { id: 'topic-mao-tu', name: 'Mạo từ', active: true },
    { id: 'topic-so-sanh', name: 'So sánh', active: true },
    { id: 'topic-du-lich', name: 'Từ vựng du lịch', active: true },
    { id: 'topic-doc-hieu', name: 'Đọc hiểu chi tiết', active: true },
    { id: 'topic-nghe-hieu', name: 'Nghe hiểu ý chính', active: true },
    { id: 'topic-viet', name: 'Viết đoạn văn', active: true },
    { id: 'topic-tuong-lai-gan', name: 'Thì tương lai gần', active: false },
  ]
}

let topics = seedTopics()

type Labels = Pick<TestDraftQuestion, 'level' | 'knowledge' | 'topicIds'>

const labels = (level: Cefr, knowledge: TestKnowledge, ...topicIds: string[]): Labels => ({
  level,
  knowledge,
  topicIds,
})

const single = (
  prompt: string,
  options: string[],
  correct: number,
  skill: TestSkill = 'GRAMMAR_VOCAB',
  label?: Labels,
): TestDraftGroup => ({
  kind: 'SINGLE',
  passage: null,
  audioAssetId: null,
  maxPlays: null,
  questions: [
    {
      type: 'SINGLE_CHOICE',
      prompt,
      skill,
      points: 1,
      explanation: null,
      rubric: null,
      wordLimit: null,
      options: options.map((text, i) => ({ text, correct: i === correct })),
      ...label,
    },
  ],
})

const placementContent: TestDraft = withIds({
  description: 'Làm lần lượt từng phần. Phần nghe được nghe tối đa 2 lần.',
  durationMinutes: 30,
  cefrBands: [20, 40, 60, 75, 90],
  shuffleOptions: true,
  groups: [
    single(
      'She ___ a teacher.',
      ['is', 'are', 'am'],
      0,
      'GRAMMAR_VOCAB',
      labels('A1', 'GRAMMAR', 'topic-to-be'),
    ),
    single(
      'I have lived here ___ 2019.',
      ['for', 'since', 'from'],
      1,
      'GRAMMAR_VOCAB',
      labels('B1', 'GRAMMAR', 'topic-htht', 'topic-gioi-tu'),
    ),
    {
      kind: 'LISTENING',
      passage: 'Nghe đoạn hội thoại giữa hai người bạn.',
      audioAssetId: 'demo-listening-1',
      maxPlays: 2,
      questions: [
        {
          type: 'SINGLE_CHOICE',
          prompt: 'Họ hẹn gặp nhau ở đâu?',
          skill: 'LISTENING',
          points: 1,
          explanation: null,
          rubric: null,
          wordLimit: null,
          options: [
            { text: 'Ở thư viện', correct: true },
            { text: 'Ở quán cà phê', correct: false },
          ],
          ...labels('A2', 'COMPREHENSION', 'topic-nghe-hieu'),
        },
      ],
    },
    {
      kind: 'SINGLE',
      passage: null,
      audioAssetId: null,
      maxPlays: null,
      questions: [
        {
          type: 'ESSAY',
          prompt: 'Viết đoạn văn ngắn giới thiệu bản thân.',
          skill: 'WRITING',
          points: 5,
          explanation: null,
          rubric: 'Đủ ý, đúng ngữ pháp cơ bản.',
          wordLimit: 120,
          options: [],
          ...labels('B1', 'VOCAB', 'topic-viet'),
        },
      ],
    },
  ],
})

function seed(): Map<string, MockTest> {
  const now = '2026-11-18T08:00:00Z'
  const tests: MockTest[] = [
    {
      detail: {
        id: 'test-placement',
        title: 'Test đầu vào tổng hợp',
        purpose: 'PLACEMENT',
        scope: 'LIBRARY',
        status: 'PUBLISHED',
        ownerId: ADMIN_ID,
        ownerName: OWNER_NAMES[ADMIN_ID],
        currentVersionNumber: 1,
        hasDraft: false,
        updatedAt: now,
        versions: [{ id: 'ver-p1', number: 1, publishedAt: now }],
      },
      draft: null,
      current: placementContent,
    },
    {
      detail: {
        id: 'test-unit3',
        title: 'Kiểm tra Unit 3',
        purpose: 'TEACHING',
        scope: 'PRIVATE',
        status: 'DRAFT',
        ownerId: TEACHER_ID,
        ownerName: OWNER_NAMES[TEACHER_ID],
        currentVersionNumber: null,
        hasDraft: true,
        updatedAt: now,
        versions: [{ id: 'ver-u1', number: 1, publishedAt: null }],
      },
      draft: withIds({
        ...emptyDraft(),
        groups: [single('Choose the correct word.', ['a', 'an'], 1)],
      }),
      current: null,
    },
    {
      detail: {
        id: 'test-loi',
        title: 'Bài mẫu còn lỗi',
        purpose: 'BOTH',
        scope: 'LIBRARY',
        status: 'DRAFT',
        ownerId: ADMIN_ID,
        ownerName: OWNER_NAMES[ADMIN_ID],
        currentVersionNumber: null,
        hasDraft: true,
        updatedAt: now,
        versions: [{ id: 'ver-l1', number: 1, publishedAt: null }],
      },
      draft: withIds({ ...emptyDraft(), groups: [single('', ['', ''], -1)] }),
      current: null,
    },
  ]
  return new Map(tests.map((t) => [t.detail.id, t]))
}

let store = seed()
let placement: PlacementSetting = { testId: 'test-placement', testTitle: 'Test đầu vào tổng hợp' }

/** Đặt lại dữ liệu mock (dùng trong test). */
export function resetTestsAuthoringMock() {
  store = seed()
  topics = seedTopics()
  placement = { testId: 'test-placement', testTitle: 'Test đầu vào tổng hợp' }
}

/** Kiểm lỗi như FR-S12 (bản rút gọn cho mock). */
export function validateDraft(draft: TestDraft, purpose: TestPurpose): ValidationIssue[] {
  const issues: ValidationIssue[] = []
  const add = (path: string, code: string, message: string) => issues.push({ path, code, message })
  if (purpose !== 'TEACHING' && !draft.durationMinutes) {
    add('durationMinutes', 'DURATION_REQUIRED', 'Bài test đầu vào cần thời gian làm bài.')
  }
  if (draft.groups.every((g) => g.questions.length === 0)) {
    add('groups', 'NO_QUESTIONS', 'Bài chưa có câu hỏi nào.')
  }
  draft.groups.forEach((g, gi) => {
    const gp = `groups[${gi}]`
    if (g.kind === 'LISTENING' && !g.audioAssetId) {
      add(`${gp}.audioAssetId`, 'AUDIO_REQUIRED', 'Nhóm nghe chưa có tệp âm thanh.')
    }
    if (g.kind === 'READING' && !g.passage?.trim()) {
      add(`${gp}.passage`, 'PASSAGE_REQUIRED', 'Nhóm đọc chưa có đoạn văn.')
    }
    if (g.kind !== 'SINGLE' && g.questions.length === 0) {
      add(`${gp}.questions`, 'GROUP_EMPTY', 'Nhóm chưa có câu con.')
    }
    g.questions.forEach((q, qi) => {
      const qp = `${gp}.questions[${qi}]`
      if (!q.prompt.trim()) add(`${qp}.prompt`, 'PROMPT_REQUIRED', 'Câu hỏi chưa có nội dung.')
      if (!(typeof q.points === 'number' && q.points > 0)) {
        add(`${qp}.points`, 'POINTS_REQUIRED', 'Điểm phải lớn hơn 0.')
      }
      // Nhãn chẩn đoán (FR-S29): bắt buộc với bài Test đầu vào/Cả hai
      const topicIds = q.topicIds ?? []
      if (purpose !== 'TEACHING') {
        if (!q.level) add(`${qp}.level`, 'QUESTION_LEVEL_MISSING', 'Câu hỏi chưa gán mức CEFR')
        if (!q.knowledge) {
          add(`${qp}.knowledge`, 'QUESTION_KNOWLEDGE_MISSING', 'Câu hỏi chưa chọn loại kiến thức')
        }
        if (topicIds.length === 0) {
          add(`${qp}.topicIds`, 'QUESTION_TOPIC_MISSING', 'Câu hỏi chưa gắn chủ đề nào')
        }
      }
      if (topicIds.some((id) => topics.find((t) => t.id === id)?.active === false)) {
        add(
          `${qp}.topicIds`,
          'TOPIC_INACTIVE',
          'Câu hỏi gắn chủ đề đã ngừng dùng, hãy chọn chủ đề khác',
        )
      }
      if (q.type === 'ESSAY') return
      q.options.forEach((o, oi) => {
        if (!o.text.trim()) add(`${qp}.options[${oi}].text`, 'OPTION_EMPTY', 'Lựa chọn đang trống.')
      })
      const texts = q.options.map((o) => o.text.trim().toLowerCase()).filter(Boolean)
      if (new Set(texts).size < texts.length) {
        add(`${qp}.options`, 'OPTION_DUPLICATE', 'Có lựa chọn trùng nhau.')
      }
      if (!q.options.some((o) => o.correct)) {
        add(`${qp}.options`, 'NO_CORRECT_OPTION', 'Chưa đánh dấu đáp án đúng.')
      }
    })
  })
  return issues
}

function toPaper(title: string, draft: TestDraft): PaperView {
  return {
    title,
    description: draft.description,
    durationMinutes: draft.durationMinutes,
    groups: draft.groups.map((g) => ({
      id: g.id!,
      kind: g.kind,
      passage: g.passage ?? null,
      audioAssetId: g.audioAssetId ?? null,
      maxPlays: g.maxPlays ?? null,
      questions: g.questions.map((q) => ({
        id: q.id!,
        type: q.type,
        prompt: q.prompt,
        skill: q.skill,
        points: q.points,
        wordLimit: q.wordLimit ?? null,
        options: q.options.map((o) => ({ id: o.id!, text: o.text })),
      })),
    })),
  }
}

const CEFR = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2'] as const

function score(draft: TestDraft, answers: AnswerInput[]): PreviewScoreResult {
  const byQuestion = new Map(answers.map((a) => [a.questionId, a]))
  const skills = new Map<TestSkill, { earned: number; max: number; pending: boolean }>()
  const results: PreviewScoreResult['answers'] = []
  for (const q of draft.groups.flatMap((g) => g.questions)) {
    const s = skills.get(q.skill) ?? { earned: 0, max: 0, pending: false }
    s.max += q.points
    if (q.type === 'ESSAY') {
      s.pending = true
      results.push({ questionId: q.id!, points: null })
    } else {
      const chosen = [...(byQuestion.get(q.id!)?.selectedOptionIds ?? [])].sort()
      const correct = q.options
        .filter((o) => o.correct)
        .map((o) => o.id!)
        .sort()
      const ok = chosen.length > 0 && chosen.join() === correct.join()
      if (ok) s.earned += q.points
      results.push({ questionId: q.id!, points: ok ? q.points : 0 })
    }
    skills.set(q.skill, s)
  }
  const cefrOf = (earned: number, max: number) => {
    const pct = max > 0 ? (earned / max) * 100 : 0
    let level = 0
    draft.cefrBands.forEach((b, i) => {
      if (pct >= b) level = i + 1
    })
    return CEFR[level]
  }
  const list = [...skills.entries()].map(([skill, s]) => ({
    skill,
    earned: s.earned,
    max: s.max,
    pending: s.pending,
    cefr: s.pending ? null : cefrOf(s.earned, s.max),
  }))
  const earned = list.reduce((a, s) => a + s.earned, 0)
  const max = list.reduce((a, s) => a + s.max, 0)
  return {
    skills: list,
    overallCefr: list.some((s) => s.pending) ? null : cefrOf(earned, max),
    score: earned,
    maxScore: max,
    answers: results,
  }
}

function find(id: string) {
  const test = store.get(id)
  return test ?? null
}

function editable(test: MockTest, who: ReturnType<typeof caller>) {
  return who.role === 'ADMIN' || test.detail.ownerId === who.id
}

function touch(test: MockTest) {
  test.detail = { ...test.detail, updatedAt: new Date().toISOString() }
}

// Âm thanh mẫu: WAV im lặng 0,5 giây để trình phát của trình duyệt mở được
function silentWav(): ArrayBuffer {
  const rate = 8000
  const samples = rate / 2
  const buffer = new ArrayBuffer(44 + samples)
  const view = new DataView(buffer)
  const write = (offset: number, text: string) =>
    [...text].forEach((c, i) => view.setUint8(offset + i, c.charCodeAt(0)))
  write(0, 'RIFF')
  view.setUint32(4, 36 + samples, true)
  write(8, 'WAVE')
  write(12, 'fmt ')
  view.setUint32(16, 16, true)
  view.setUint16(20, 1, true)
  view.setUint16(22, 1, true)
  view.setUint32(24, rate, true)
  view.setUint32(28, rate, true)
  view.setUint16(32, 1, true)
  view.setUint16(34, 8, true)
  write(36, 'data')
  view.setUint32(40, samples, true)
  for (let i = 0; i < samples; i++) view.setUint8(44 + i, 128)
  return buffer
}

export const testsAuthoringHandlers: RequestHandler[] = [
  http.get(`${API}/tests`, ({ request }) => {
    const who = caller(request)
    const url = new URL(request.url)
    const purpose = url.searchParams.get('purpose')
    const status = url.searchParams.get('status')
    const scope = url.searchParams.get('scope')
    const q = url.searchParams.get('q')?.toLowerCase()
    const rows = [...store.values()]
      .map((t) => t.detail)
      .filter((d) =>
        who.role === 'ADMIN'
          ? true
          : d.ownerId === who.id || (d.scope === 'LIBRARY' && d.status === 'PUBLISHED'),
      )
      .filter((d) => !purpose || d.purpose === purpose)
      .filter((d) => !status || d.status === status)
      .filter((d) => !scope || d.scope === scope)
      .filter((d) => !q || d.title.toLowerCase().includes(q))
      .map(({ versions: _v, ...summary }) => summary)
    return HttpResponse.json(rows)
  }),

  http.post(`${API}/tests`, async ({ request }) => {
    const who = caller(request)
    const body = (await request.json()) as { title: string; purpose: TestPurpose }
    if (!body.title?.trim()) {
      return HttpResponse.json(
        {
          status: 400,
          code: 'VALIDATION_FAILED',
          detail: 'Dữ liệu chưa hợp lệ',
          errors: [{ field: 'title', message: 'Tên bài không được để trống' }],
        },
        { status: 400 },
      )
    }
    if (who.role === 'TEACHER' && body.purpose === 'PLACEMENT') {
      return problem(403, 'FORBIDDEN', 'Giáo viên không tạo được bài test đầu vào')
    }
    const id = newId('test')
    const test: MockTest = {
      detail: {
        id,
        title: body.title.trim(),
        purpose: body.purpose,
        scope: who.role === 'ADMIN' ? 'LIBRARY' : 'PRIVATE',
        status: 'DRAFT',
        ownerId: who.id,
        ownerName: OWNER_NAMES[who.id],
        currentVersionNumber: null,
        hasDraft: true,
        updatedAt: new Date().toISOString(),
        versions: [{ id: newId('ver'), number: 1, publishedAt: null }],
      },
      draft: {
        ...emptyDraft(),
        durationMinutes: body.purpose === 'TEACHING' ? null : 30,
      },
      current: null,
    }
    store.set(id, test)
    return HttpResponse.json(test.detail, { status: 201 })
  }),

  http.get(`${API}/tests/:id`, ({ params, request }) => {
    const test = find(String(params.id))
    if (!test || !editable(test, caller(request)))
      return problem(404, 'NOT_FOUND', 'Không tìm thấy')
    return HttpResponse.json(test.detail)
  }),

  http.get(`${API}/tests/:id/draft`, ({ params, request }) => {
    const test = find(String(params.id))
    if (!test || !editable(test, caller(request)))
      return problem(404, 'NOT_FOUND', 'Không tìm thấy')
    if (!test.draft) {
      // R-13: sửa bài đã xuất bản thì sao chép bản hiện hành sang bản nháp mới
      test.draft = structuredClone(test.current ?? emptyDraft())
      const next = (test.detail.versions.at(-1)?.number ?? 0) + 1
      test.detail = {
        ...test.detail,
        hasDraft: true,
        versions: [...test.detail.versions, { id: newId('ver'), number: next, publishedAt: null }],
      }
    }
    return HttpResponse.json({ ...test.draft, title: test.detail.title })
  }),

  http.put(`${API}/tests/:id/draft`, async ({ params, request }) => {
    const test = find(String(params.id))
    if (!test || !editable(test, caller(request)))
      return problem(404, 'NOT_FOUND', 'Không tìm thấy')
    const body = (await request.json()) as TestDraft
    const title = body.title?.trim()
    if (!title || title.length > 200)
      return problem(400, 'VALIDATION_FAILED', 'Tên bài không hợp lệ')
    test.draft = withIds({ ...body, title: undefined })
    test.detail = { ...test.detail, title, hasDraft: true }
    touch(test)
    return HttpResponse.json({
      savedAt: new Date().toISOString(),
      issues: validateDraft(test.draft, test.detail.purpose),
    })
  }),

  http.post(`${API}/tests/:id/publish`, ({ params, request }) => {
    const test = find(String(params.id))
    if (!test || !editable(test, caller(request)))
      return problem(404, 'NOT_FOUND', 'Không tìm thấy')
    if (!test.draft) return problem(409, 'INVALID_STATE_TRANSITION', 'Không có bản nháp')
    let issues = validateDraft(test.draft, test.detail.purpose)
    if (issues.length === 0 && test.detail.title.toLowerCase().includes('lỗi')) {
      // Kịch bản demo: bài có chữ "lỗi" trong tên luôn bị chặn
      issues = [{ path: 'groups', code: 'DEMO', message: 'Bài mẫu dùng để thử danh sách lỗi.' }]
    }
    if (issues.length > 0) {
      return problem(422, 'TEST_INVALID', 'Bài kiểm tra còn lỗi', { issues })
    }
    const now = new Date().toISOString()
    const versions = test.detail.versions.slice()
    const last = versions.at(-1)!
    versions[versions.length - 1] = { ...last, publishedAt: now }
    test.current = test.draft
    test.draft = null
    test.detail = {
      ...test.detail,
      status: 'PUBLISHED',
      currentVersionNumber: last.number,
      hasDraft: false,
      updatedAt: now,
      versions,
    }
    return HttpResponse.json(test.detail)
  }),

  http.post(`${API}/tests/:id/unpublish`, ({ params, request }) => {
    const test = find(String(params.id))
    if (!test || !editable(test, caller(request)))
      return problem(404, 'NOT_FOUND', 'Không tìm thấy')
    if (test.detail.status !== 'PUBLISHED') {
      return problem(409, 'INVALID_STATE_TRANSITION', 'Bài chưa xuất bản')
    }
    test.detail = { ...test.detail, status: 'UNPUBLISHED' }
    touch(test)
    if (placement.testId === test.detail.id) placement = { testId: null, testTitle: null }
    return HttpResponse.json(test.detail)
  }),

  http.post(`${API}/tests/:id/duplicate`, ({ params, request }) => {
    const who = caller(request)
    const source = find(String(params.id))
    if (!source) return problem(404, 'NOT_FOUND', 'Không tìm thấy')
    const content = structuredClone(source.draft ?? source.current ?? emptyDraft())
    const strip = (d: TestDraft): TestDraft => ({
      ...d,
      groups: d.groups.map(({ id: _g, ...g }) => ({
        ...g,
        questions: g.questions.map(({ id: _q, ...q }) => ({
          ...q,
          options: q.options.map(({ id: _o, ...o }) => o),
        })),
      })),
    })
    const id = newId('test')
    const copy: MockTest = {
      detail: {
        ...source.detail,
        id,
        title: `${source.detail.title} (bản sao)`,
        purpose:
          who.role === 'TEACHER' && source.detail.purpose === 'PLACEMENT'
            ? 'TEACHING'
            : source.detail.purpose,
        scope: who.role === 'ADMIN' ? 'LIBRARY' : 'PRIVATE',
        status: 'DRAFT',
        ownerId: who.id,
        ownerName: OWNER_NAMES[who.id],
        currentVersionNumber: null,
        hasDraft: true,
        updatedAt: new Date().toISOString(),
        versions: [{ id: newId('ver'), number: 1, publishedAt: null }],
      },
      draft: withIds(strip(content)),
      current: null,
    }
    store.set(id, copy)
    return HttpResponse.json(copy.detail, { status: 201 })
  }),

  http.delete(`${API}/tests/:id`, ({ params, request }) => {
    const test = find(String(params.id))
    if (!test || !editable(test, caller(request)))
      return problem(404, 'NOT_FOUND', 'Không tìm thấy')
    if (test.detail.currentVersionNumber !== null) {
      return problem(409, 'INVALID_STATE_TRANSITION', 'Bài đã xuất bản thì không xóa được')
    }
    store.delete(test.detail.id)
    return new HttpResponse(null, { status: 204 })
  }),

  http.post(`${API}/tests/:id/preview`, ({ params, request }) => {
    const test = find(String(params.id))
    if (!test || !editable(test, caller(request)))
      return problem(404, 'NOT_FOUND', 'Không tìm thấy')
    return HttpResponse.json(toPaper(test.detail.title, test.draft ?? test.current ?? emptyDraft()))
  }),

  http.post(`${API}/tests/:id/preview/score`, async ({ params, request }) => {
    const test = find(String(params.id))
    if (!test || !editable(test, caller(request)))
      return problem(404, 'NOT_FOUND', 'Không tìm thấy')
    const body = (await request.json()) as { answers: AnswerInput[] }
    return HttpResponse.json(score(test.draft ?? test.current ?? emptyDraft(), body.answers ?? []))
  }),

  http.post(`${API}/test-media`, async () => {
    const upload: AudioUpload = {
      assetId: newId('asset'),
      contentType: 'audio/wav',
      sizeBytes: 4044,
    }
    return HttpResponse.json(upload, { status: 201 })
  }),

  http.get(`${API}/test-media/:assetId`, () =>
    HttpResponse.arrayBuffer(silentWav(), {
      headers: {
        'Content-Type': 'audio/wav',
        'Cache-Control': 'private, no-store',
        'X-Content-Type-Options': 'nosniff',
      },
    }),
  ),

  // Danh mục chủ đề (FR-S29): A, T đọc; chỉ A thêm/sửa; trùng tên → 409 TOPIC_NAME_TAKEN
  http.get(`${API}/test-topics`, ({ request }) => {
    const active = new URL(request.url).searchParams.get('active')
    const list = topics
      .filter((t) => active === null || String(t.active) === active)
      .sort((a, b) => a.name.localeCompare(b.name, 'vi'))
    return HttpResponse.json(list)
  }),

  http.post(`${API}/test-topics`, async ({ request }) => {
    if (caller(request).role !== 'ADMIN') return problem(403, 'FORBIDDEN', 'Không có quyền')
    const { name } = (await request.json()) as { name?: string }
    const clean = name?.trim() ?? ''
    if (!clean) return problem(400, 'VALIDATION_FAILED', 'Chưa nhập tên chủ đề')
    if (topics.some((t) => t.name.toLowerCase() === clean.toLowerCase())) {
      return problem(409, 'TOPIC_NAME_TAKEN', 'Đã có chủ đề cùng tên')
    }
    const topic: TestTopic = { id: newId('topic'), name: clean, active: true }
    topics = [...topics, topic]
    return HttpResponse.json(topic, { status: 201 })
  }),

  http.patch(`${API}/test-topics/:id`, async ({ params, request }) => {
    if (caller(request).role !== 'ADMIN') return problem(403, 'FORBIDDEN', 'Không có quyền')
    const topic = topics.find((t) => t.id === params.id)
    if (!topic) return problem(404, 'NOT_FOUND', 'Không tìm thấy')
    const patch = (await request.json()) as { name?: string; active?: boolean }
    const name = patch.name?.trim()
    if (patch.name !== undefined && !name) {
      return problem(400, 'VALIDATION_FAILED', 'Chưa nhập tên chủ đề')
    }
    if (
      name &&
      topics.some((t) => t.id !== topic.id && t.name.toLowerCase() === name.toLowerCase())
    ) {
      return problem(409, 'TOPIC_NAME_TAKEN', 'Đã có chủ đề cùng tên')
    }
    const updated: TestTopic = {
      ...topic,
      ...(name ? { name } : {}),
      ...(patch.active === undefined ? {} : { active: patch.active }),
    }
    topics = topics.map((t) => (t.id === topic.id ? updated : t))
    return HttpResponse.json(updated)
  }),

  http.get(`${API}/placement/setting`, () => HttpResponse.json(placement)),

  http.put(`${API}/placement/setting`, async ({ request }) => {
    const { testId } = (await request.json()) as { testId: string | null }
    if (testId === null) {
      placement = { testId: null, testTitle: null, aimTests: placement.aimTests ?? [] }
      return HttpResponse.json(placement)
    }
    const test = find(testId)
    if (!test) return problem(404, 'NOT_FOUND', 'Không tìm thấy')
    if (test.detail.status !== 'PUBLISHED' || test.detail.purpose === 'TEACHING') {
      return problem(
        422,
        'VALIDATION_FAILED',
        'Chỉ đặt được bài đã xuất bản có mục đích Test đầu vào hoặc Cả hai.',
      )
    }
    placement = { testId, testTitle: test.detail.title, aimTests: placement.aimTests ?? [] }
    return HttpResponse.json(placement)
  }),

  http.put(`${API}/placement/setting/aims/:goalType`, async ({ params, request }) => {
    const goalType = String(params.goalType) as NonNullable<
      typeof placement.aimTests
    >[number]['goalType']
    const { testId } = (await request.json()) as { testId: string | null }
    const currentAimTests = (placement.aimTests ?? []).filter((a) => a.goalType !== goalType)
    if (testId === null) {
      placement = { ...placement, aimTests: currentAimTests }
      return HttpResponse.json(placement)
    }
    const test = find(testId)
    if (!test) return problem(404, 'NOT_FOUND', 'Không tìm thấy')
    if (test.detail.status !== 'PUBLISHED' || test.detail.purpose === 'TEACHING') {
      return problem(
        422,
        'VALIDATION_FAILED',
        'Chỉ đặt được bài đã xuất bản có mục đích Test đầu vào hoặc Cả hai.',
      )
    }
    placement = {
      ...placement,
      aimTests: [...currentAimTests, { goalType, testId, testTitle: test.detail.title }],
    }
    return HttpResponse.json(placement)
  }),
]
