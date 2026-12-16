import { http, HttpResponse, type RequestHandler } from 'msw'
import type {
  AttemptAnswerResult,
  AttemptResult,
  AttemptSource,
  AttemptStatus,
  AttemptView,
  Cefr,
  CefrResult,
  Diagnosis,
  GradingItem,
  GradingView,
  MyAttempt,
  PaperQuestion,
  PaperView,
  PlacementAim,
  PlacementInfo,
  PlacementStartRequest,
  PreliminaryProficiency,
  SkillResult,
  TestKnowledge,
  TestSkill,
  UnknownWord,
  VocabLevel,
  WordCefr,
} from '@/lib/api/types'

/**
 * Mock test thử trình độ, làm bài, chấm (002, U6) theo contracts/rest-api.md, kể cả phần
 * "Bổ sung 2026-11-25": đánh dấu từ (`unknown-words`) và `diagnosis`. Đáp án chỉ nằm trong
 * `KEY`, không bao giờ trả cho người làm với lượt PLACEMENT (FR-S20).
 */

const API = '*/api/v1'
export const MOCK_STUDENT_ID = 'user-student-1'
const ADMIN_ID = 'user-admin-1'
const TEACHER_NAMES: Record<string, string> = {
  'user-teacher-1': 'Nguyễn Thị Lan',
  'user-teacher-2': 'Trần Văn Minh',
}
const DEADLINE_GRACE_MS = 30_000
const MAX_WORDS = 50

const problem = (status: number, code: string, detail: string, extra?: object) =>
  HttpResponse.json({ status, code, detail, ...extra }, { status })

function callerId(request: Request): string {
  return request.headers.get('Authorization')?.replace('Bearer mock-token-', '') ?? MOCK_STUDENT_ID
}

// ---------------------------------------------------------------------------
// Đề mẫu: 10 câu, đủ nhãn mức / loại kiến thức / chủ đề (FR-S29)
// ---------------------------------------------------------------------------

interface QuestionMeta {
  level: Cefr
  knowledge: TestKnowledge
  topics: string[]
  correct: string[]
  rubric?: string
}

const TOPICS: Record<string, string> = {
  't-prep': 'Giới từ',
  't-pp': 'Hiện tại hoàn thành',
  't-adj': 'Tính từ miêu tả',
  't-listen': 'Nghe chi tiết',
  't-main': 'Đọc ý chính',
  't-para': 'Viết đoạn văn',
}

const q = (
  id: string,
  type: PaperQuestion['type'],
  skill: TestSkill,
  prompt: string,
  options: string[],
  points = 1,
  wordLimit: number | null = null,
): PaperQuestion => ({
  id,
  type,
  skill,
  prompt,
  points,
  wordLimit,
  options: options.map((text, i) => ({ id: `${id}-o${i + 1}`, text })),
})

export const MOCK_PAPER: PaperView = {
  title: 'Test thử trình độ tiếng Anh',
  description: 'Làm lần lượt từng phần. Câu trả lời được lưu tự động.',
  durationMinutes: 20,
  groups: [
    {
      id: 'g1',
      kind: 'SINGLE',
      passage: null,
      audioAssetId: null,
      maxPlays: null,
      questions: [
        q('q1', 'SINGLE_CHOICE', 'GRAMMAR_VOCAB', 'She is good ___ English.', [
          'at',
          'in',
          'on',
          'for',
        ]),
      ],
    },
    {
      id: 'g2',
      kind: 'SINGLE',
      passage: null,
      audioAssetId: null,
      maxPlays: null,
      questions: [
        q('q2', 'SINGLE_CHOICE', 'GRAMMAR_VOCAB', 'The meeting is ___ Monday morning.', [
          'in',
          'on',
          'at',
        ]),
      ],
    },
    {
      id: 'g3',
      kind: 'SINGLE',
      passage: null,
      audioAssetId: null,
      maxPlays: null,
      questions: [
        q('q3', 'SINGLE_CHOICE', 'GRAMMAR_VOCAB', 'I ___ never been to Japan.', [
          'have',
          'has',
          'am',
        ]),
      ],
    },
    {
      id: 'g4',
      kind: 'SINGLE',
      passage: null,
      audioAssetId: null,
      maxPlays: null,
      questions: [
        q(
          'q4',
          'MULTI_CHOICE',
          'GRAMMAR_VOCAB',
          'Choose the words that mean "very big".',
          ['huge', 'enormous', 'tiny'],
          2,
        ),
      ],
    },
    {
      id: 'g5',
      kind: 'SINGLE',
      passage: null,
      audioAssetId: null,
      maxPlays: null,
      questions: [
        q('q5', 'SINGLE_CHOICE', 'GRAMMAR_VOCAB', 'A reliable friend is someone you can ___.', [
          'trust',
          'ignore',
          'forget',
        ]),
      ],
    },
    {
      id: 'g-listen',
      kind: 'LISTENING',
      passage: null,
      audioAssetId: 'asset-listen-1',
      maxPlays: 2,
      questions: [
        q('q6', 'SINGLE_CHOICE', 'LISTENING', 'Where does the speaker work?', [
          'In a bank',
          'In a school',
          'In a shop',
        ]),
        q('q7', 'SINGLE_CHOICE', 'LISTENING', 'What time does the train leave?', [
          '7:15',
          '7:50',
          '8:15',
        ]),
      ],
    },
    {
      id: 'g-read',
      kind: 'READING',
      passage:
        'Tom lives in a small town near the sea. Every morning he walks to the harbour to buy fresh fish for his restaurant.',
      audioAssetId: null,
      maxPlays: null,
      questions: [
        q('q8', 'SINGLE_CHOICE', 'READING', 'Where does Tom live?', [
          'In a big city',
          'In a small town',
          'On a farm',
        ]),
        q('q9', 'SINGLE_CHOICE', 'READING', 'Why does Tom go to the harbour?', [
          'To swim',
          'To buy fish',
          'To catch a boat',
        ]),
      ],
    },
    {
      id: 'g-essay',
      kind: 'SINGLE',
      passage: null,
      audioAssetId: null,
      maxPlays: null,
      questions: [
        q(
          'q10',
          'ESSAY',
          'WRITING',
          'Write a short paragraph about your daily routine.',
          [],
          5,
          50,
        ),
      ],
    },
  ],
}

const KEY: Record<string, QuestionMeta> = {
  q1: { level: 'A1', knowledge: 'GRAMMAR', topics: ['t-prep'], correct: ['q1-o1'] },
  q2: { level: 'A2', knowledge: 'GRAMMAR', topics: ['t-prep'], correct: ['q2-o2'] },
  q3: { level: 'B1', knowledge: 'GRAMMAR', topics: ['t-pp', 't-prep'], correct: ['q3-o1'] },
  q4: { level: 'A2', knowledge: 'VOCAB', topics: ['t-adj'], correct: ['q4-o1', 'q4-o2'] },
  q5: { level: 'B1', knowledge: 'VOCAB', topics: ['t-adj'], correct: ['q5-o1'] },
  q6: { level: 'A2', knowledge: 'COMPREHENSION', topics: ['t-listen'], correct: ['q6-o1'] },
  q7: { level: 'B1', knowledge: 'COMPREHENSION', topics: ['t-listen'], correct: ['q7-o1'] },
  q8: { level: 'A1', knowledge: 'COMPREHENSION', topics: ['t-main'], correct: ['q8-o2'] },
  q9: { level: 'A2', knowledge: 'COMPREHENSION', topics: ['t-main'], correct: ['q9-o2'] },
  q10: {
    level: 'B1',
    knowledge: 'COMPREHENSION',
    topics: ['t-para'],
    correct: [],
    rubric: 'Đủ 3 ý (sáng, chiều, tối): 3 điểm; ngữ pháp đúng: 1 điểm; từ vựng đa dạng: 1 điểm.',
  },
}

const ALL_QUESTIONS: PaperQuestion[] = MOCK_PAPER.groups.flatMap((g) => g.questions)
const QUESTION = Object.fromEntries(ALL_QUESTIONS.map((x) => [x.id, x]))

// Danh sách từ phân mức thu nhỏ (thay CEFR-J); từ không có = trên B2 (R-21)
const VOCAB: Record<string, Cefr> = {
  she: 'A1',
  is: 'A1',
  good: 'A1',
  at: 'A1',
  in: 'A1',
  on: 'A1',
  for: 'A1',
  english: 'A1',
  the: 'A1',
  a: 'A1',
  i: 'A1',
  to: 'A1',
  you: 'A1',
  can: 'A1',
  big: 'A1',
  very: 'A1',
  monday: 'A1',
  morning: 'A1',
  friend: 'A1',
  live: 'A1',
  lives: 'A1',
  town: 'A1',
  sea: 'A1',
  small: 'A1',
  fish: 'A1',
  buy: 'A1',
  every: 'A1',
  he: 'A1',
  his: 'A1',
  where: 'A1',
  does: 'A1',
  what: 'A1',
  time: 'A1',
  train: 'A1',
  leave: 'A1',
  school: 'A1',
  shop: 'A1',
  bank: 'A1',
  city: 'A1',
  work: 'A1',
  swim: 'A1',
  boat: 'A1',
  write: 'A1',
  about: 'A1',
  your: 'A1',
  farm: 'A1',
  why: 'A1',
  go: 'A1',
  walks: 'A1',
  am: 'A1',
  have: 'A1',
  has: 'A1',
  meeting: 'A2',
  never: 'A2',
  been: 'A2',
  japan: 'A2',
  words: 'A1',
  mean: 'A2',
  choose: 'A2',
  someone: 'A2',
  near: 'A2',
  fresh: 'A2',
  restaurant: 'A2',
  short: 'A1',
  daily: 'A2',
  speaker: 'B1',
  catch: 'A2',
  huge: 'B1',
  tiny: 'B1',
  trust: 'B1',
  ignore: 'B1',
  forget: 'A2',
  routine: 'B1',
  paragraph: 'B1',
  reliable: 'B2',
  enormous: 'B2',
  harbour: 'B2',
  that: 'A1',
  of: 'A1',
}

function wordCefr(word: string): WordCefr {
  return VOCAB[word] ?? 'ABOVE_B2'
}

function wordsOf(text: string | null | undefined): string[] {
  return (text ?? '').toLowerCase().match(/[\p{L}]+(?:['’-][\p{L}]+)*/gu) ?? []
}

/** Mọi từ đã hiển thị trong đề (câu, lựa chọn, đoạn đọc), dùng để tính mức từ vựng. */
const SHOWN_WORDS = new Set(
  MOCK_PAPER.groups.flatMap((g) => [
    ...wordsOf(g.passage),
    ...g.questions.flatMap((x) => [
      ...wordsOf(x.prompt),
      ...x.options.flatMap((o) => wordsOf(o.text)),
    ]),
  ]),
)

const LEVELS: Cefr[] = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2']
const LEVEL_PASS = 0.7
const VOCAB_KNOWN = 0.9

// ---------------------------------------------------------------------------
// Trạng thái
// ---------------------------------------------------------------------------

interface MockAttempt {
  id: string
  studentId: string
  studentName: string
  source: AttemptSource
  status: AttemptStatus
  startedAt: string
  deadlineAt: string | null
  submittedAt: string | null
  answers: Record<string, { selectedOptionIds: string[] | null; textAnswer: string | null }>
  plays: Record<string, number>
  unknownWords: Record<string, string[]>
  audioIssueReported: boolean
  grades: Record<string, { points: number; comment: string | null }>
  graderId: string | null
  aim?: PlacementAim | null
}

interface PlacementState {
  available: boolean
  canStart: boolean
  nextAllowedAt: string | null
  lastAttemptId: string | null
  retakeGranted: Set<string>
}

let attempts: Record<string, MockAttempt> = {}
let placement: PlacementState
let seq = 0

const iso = (ms: number) => new Date(ms).toISOString()

function newAttempt(partial: Partial<MockAttempt> & { id: string }): MockAttempt {
  const now = Date.now()
  return {
    studentId: MOCK_STUDENT_ID,
    studentName: 'Phạm Minh Anh',
    source: 'PLACEMENT',
    status: 'IN_PROGRESS',
    startedAt: iso(now),
    deadlineAt: iso(now + (MOCK_PAPER.durationMinutes ?? 20) * 60_000),
    submittedAt: null,
    answers: {},
    plays: {},
    unknownWords: {},
    audioIssueReported: false,
    grades: {},
    graderId: null,
    ...partial,
  }
}

/** Đặt lại dữ liệu mock (gọi trong `beforeEach` của test). */
export function resetTestsTakingMock() {
  seq = 0
  const submitted = Date.now() - 2 * 86_400_000
  attempts = {
    // Lượt đã nộp của người khác, còn tự luận chờ chấm và có báo lỗi âm thanh
    'att-graded-1': newAttempt({
      id: 'att-graded-1',
      studentId: 'user-student-under16',
      studentName: 'Lê Thu Hà',
      status: 'AWAITING_GRADING',
      startedAt: iso(submitted - 15 * 60_000),
      submittedAt: iso(submitted),
      audioIssueReported: true,
      answers: {
        q1: { selectedOptionIds: ['q1-o1'], textAnswer: null },
        q2: { selectedOptionIds: ['q2-o1'], textAnswer: null },
        q3: { selectedOptionIds: ['q3-o2'], textAnswer: null },
        q10: {
          selectedOptionIds: null,
          textAnswer:
            'I get up at six. I go to school by bus. In the evening I do my homework and read books.',
        },
      },
    }),
  }
  placement = {
    available: true,
    canStart: true,
    nextAllowedAt: null,
    lastAttemptId: null,
    retakeGranted: new Set(),
  }
}
resetTestsTakingMock()

/** Chỉnh trạng thái test đầu vào cho test (bài chưa đặt, chưa tới hạn làm lại…). */
export function setPlacementMock(patch: Partial<Omit<PlacementState, 'retakeGranted'>>) {
  placement = { ...placement, ...patch }
}

/** Thêm/ghi đè một lượt làm cho test; trả id. */
export function seedAttempt(partial: Partial<MockAttempt> & { id: string }): string {
  attempts[partial.id] = newAttempt(partial)
  return partial.id
}

export function getMockAttempt(id: string): MockAttempt | undefined {
  return attempts[id]
}

// ---------------------------------------------------------------------------
// Chấm và chẩn đoán (bản thu nhỏ của `TestScoring` + `Diagnosis`, R-20, R-21)
// ---------------------------------------------------------------------------

function questionPoints(a: MockAttempt, question: PaperQuestion): number | null {
  if (question.type === 'ESSAY') return a.grades[question.id]?.points ?? null
  const chosen = [...(a.answers[question.id]?.selectedOptionIds ?? [])].sort()
  const correct = [...KEY[question.id].correct].sort()
  return chosen.length === correct.length && chosen.every((id, i) => id === correct[i])
    ? question.points
    : 0
}

function levelOf(items: { level: Cefr; earned: number; max: number }[]): CefrResult {
  let reached: CefrResult = 'BELOW_A1'
  for (const level of LEVELS) {
    const atLevel = items.filter((x) => x.level === level)
    if (atLevel.length === 0) continue
    const earned = atLevel.reduce((s, x) => s + x.earned, 0)
    const max = atLevel.reduce((s, x) => s + x.max, 0)
    if (earned / max < LEVEL_PASS) break
    reached = level
  }
  return reached
}

function vocabLevelOf(a: MockAttempt): VocabLevel {
  const marked = new Set(Object.values(a.unknownWords).flat())
  let reached: VocabLevel = 'BELOW_A1'
  for (const level of ['A1', 'A2', 'B1', 'B2'] as Cefr[]) {
    const shown = [...SHOWN_WORDS].filter((w) => wordCefr(w) === level)
    if (shown.length === 0) continue
    const known = shown.filter((w) => !marked.has(w)).length
    if (known / shown.length < VOCAB_KNOWN) break
    reached = level
  }
  return reached
}

function unknownWordList(a: MockAttempt): UnknownWord[] {
  const words = [...new Set(Object.values(a.unknownWords).flat())].sort()
  return words.map((word) => ({ word, cefr: wordCefr(word) }))
}

function score(a: MockAttempt) {
  const graded = ALL_QUESTIONS.map((question) => ({
    question,
    meta: KEY[question.id],
    earned: questionPoints(a, question),
  }))
  const scored = graded.filter((x) => x.earned != null) as {
    question: PaperQuestion
    meta: QuestionMeta
    earned: number
  }[]

  const skills: SkillResult[] = (
    ['LISTENING', 'READING', 'GRAMMAR_VOCAB', 'WRITING', 'SPEAKING'] as TestSkill[]
  )
    .filter((skill) => graded.some((x) => x.question.skill === skill))
    .map((skill) => {
      const all = graded.filter((x) => x.question.skill === skill)
      const done = scored.filter((x) => x.question.skill === skill)
      const pending = done.length < all.length
      return {
        skill,
        earned: done.reduce((s, x) => s + x.earned, 0),
        max: all.reduce((s, x) => s + x.question.points, 0),
        pending,
        cefr: pending
          ? null
          : levelOf(
              done.map((x) => ({ level: x.meta.level, earned: x.earned, max: x.question.points })),
            ),
      }
    })

  const knowledge = (['GRAMMAR', 'VOCAB', 'COMPREHENSION'] as TestKnowledge[])
    .map((k) => {
      const items = scored.filter((x) => x.meta.knowledge === k)
      return {
        knowledge: k,
        earned: items.reduce((s, x) => s + x.earned, 0),
        max: items.reduce((s, x) => s + x.question.points, 0),
      }
    })
    .filter((x) => x.max > 0)

  const weakTopics = Object.keys(TOPICS)
    .map((topicId) => {
      const items = scored.filter((x) => x.meta.topics.includes(topicId))
      const wrong = items.filter((x) => x.earned < x.question.points).length
      return { topicId, name: TOPICS[topicId], wrong, total: items.length }
    })
    .filter((t) => t.total >= 2 && t.wrong / t.total >= 0.5)
    .sort((x, y) => y.wrong / y.total - x.wrong / x.total)

  const vocabItems = knowledge.find((k) => k.knowledge === 'VOCAB')
  const diagnosis: Diagnosis = {
    knowledge,
    weakTopics,
    vocabLevel: vocabLevelOf(a),
    // Như backend: bài không có câu Từ vựng thì null
    vocabCorrect: vocabItems ? { earned: vocabItems.earned, max: vocabItems.max } : null,
    unknownWords: unknownWordList(a),
  }

  const total = scored.reduce((s, x) => s + x.earned, 0)
  const maxScore = ALL_QUESTIONS.reduce((s, x) => s + x.points, 0)
  return {
    skills,
    overallCefr: levelOf(
      scored.map((x) => ({ level: x.meta.level, earned: x.earned, max: x.question.points })),
    ),
    score: total,
    maxScore,
    diagnosis,
  }
}

/** `staff`: màn chấm/hồ sơ của nhân sự thấy điểm từng câu (T249); chủ lượt thì ẩn. */
function resultOf(a: MockAttempt, staff = false): AttemptResult {
  const s = score(a)
  const answers: AttemptAnswerResult[] = ALL_QUESTIONS.map((question) => ({
    questionId: question.id,
    yourAnswer: a.answers[question.id] ?? { selectedOptionIds: null, textAnswer: null },
    // như backend: test đầu vào không trả điểm từng câu trắc nghiệm cho chủ lượt (FR-S20)
    points:
      !staff && a.source === 'PLACEMENT' && question.type !== 'ESSAY'
        ? null
        : questionPoints(a, question),
    graderComment: a.grades[question.id]?.comment ?? null,
  }))
  const late = !!(a.deadlineAt && a.submittedAt && a.submittedAt > a.deadlineAt)
  return {
    id: a.id,
    source: a.source,
    testTitle: MOCK_PAPER.title,
    paper: MOCK_PAPER,
    status: a.status as AttemptResult['status'],
    submittedAt: a.submittedAt ?? iso(Date.now()),
    late,
    skills: s.skills,
    overallCefr: s.overallCefr,
    score: s.score,
    maxScore: s.maxScore,
    score10: Math.round((s.score / s.maxScore) * 100) / 10,
    answers,
    diagnosis: a.source === 'PLACEMENT' ? s.diagnosis : null,
    unknownWords: a.unknownWords,
    ...(a.aim ? { aim: a.aim } : {}),
  }
}

function viewOf(a: MockAttempt): AttemptView {
  return {
    id: a.id,
    source: a.source,
    status: 'IN_PROGRESS',
    startedAt: a.startedAt,
    deadlineAt: a.deadlineAt,
    serverNow: iso(Date.now()),
    paper: MOCK_PAPER,
    answers: Object.entries(a.answers).map(([questionId, v]) => ({ questionId, ...v })),
    plays: MOCK_PAPER.groups
      .filter((g) => g.kind === 'LISTENING')
      .map((g) => ({ groupId: g.id, plays: a.plays[g.id] ?? 0, maxPlays: g.maxPlays })),
    unknownWords: a.unknownWords,
    audioIssueReported: a.audioIssueReported,
    ...(a.aim ? { aim: a.aim } : {}),
  }
}

function hasEssay(): boolean {
  return ALL_QUESTIONS.some((x) => x.type === 'ESSAY')
}

function submit(a: MockAttempt) {
  a.status = hasEssay() ? 'AWAITING_GRADING' : 'COMPLETED'
  a.submittedAt = iso(Date.now())
  if (a.source === 'PLACEMENT') {
    placement.lastAttemptId = a.id
    if (placement.retakeGranted.has(a.studentId)) placement.retakeGranted.delete(a.studentId)
    placement.canStart = false
    placement.nextAllowedAt = iso(Date.now() + 30 * 86_400_000)
  }
}

/** Lượt mở đã quá hạn + 30 giây thì tự nộp khi có người mở lại (R-12). */
function autoSubmitIfExpired(a: MockAttempt) {
  if (a.status !== 'IN_PROGRESS' || !a.deadlineAt) return
  if (Date.now() > Date.parse(a.deadlineAt) + DEADLINE_GRACE_MS) submit(a)
}

function isClosed(a: MockAttempt): boolean {
  autoSubmitIfExpired(a)
  return a.status !== 'IN_PROGRESS'
}

function openPlacementAttempt(studentId: string): MockAttempt | undefined {
  return Object.values(attempts).find(
    (a) => a.studentId === studentId && a.source === 'PLACEMENT' && !isClosed(a),
  )
}

function gradingItem(a: MockAttempt): GradingItem {
  const essays = ALL_QUESTIONS.filter((x) => x.type === 'ESSAY')
  return {
    attemptId: a.id,
    source: a.source,
    studentId: a.studentId,
    studentName: a.studentName,
    testTitle: MOCK_PAPER.title,
    submittedAt: a.submittedAt ?? '',
    graderId: a.graderId,
    graderName: a.graderId ? (TEACHER_NAMES[a.graderId] ?? null) : null,
    pendingQuestions: essays.filter((x) => !a.grades[x.id]).length,
    status: a.status,
    audioIssueReported: a.audioIssueReported,
  }
}

/** Như backend: hướng dẫn chấm chỉ cho giáo vụ hoặc người được giao chấm (review B3b F4). */
function gradingView(a: MockAttempt, me: string): GradingView {
  const canGrade = me === ADMIN_ID || me === a.graderId
  return {
    attemptId: a.id,
    source: a.source,
    studentId: a.studentId,
    studentName: a.studentName,
    testTitle: MOCK_PAPER.title,
    submittedAt: a.submittedAt ?? '',
    status: a.status,
    graderId: a.graderId,
    audioIssueReported: a.audioIssueReported,
    essays: ALL_QUESTIONS.filter((x) => x.type === 'ESSAY').map((x) => ({
      questionId: x.id,
      prompt: x.prompt,
      skill: x.skill,
      maxPoints: x.points,
      rubric: canGrade ? (KEY[x.id].rubric ?? null) : null,
      wordLimit: x.wordLimit,
      textAnswer: a.answers[x.id]?.textAnswer ?? null,
      points: a.grades[x.id]?.points ?? null,
      comment: a.grades[x.id]?.comment ?? null,
    })),
    result: isClosed(a) ? resultOf(a, true) : null,
  }
}

/** Khối `preliminary` của hồ sơ năng lực (FR-S19, FR-S31); dùng lại ở mock `learning.ts`. */
export function preliminaryFor(studentId: string): PreliminaryProficiency | null {
  const latest = Object.values(attempts)
    .filter((a) => a.studentId === studentId && a.source === 'PLACEMENT' && a.submittedAt)
    .sort((x, y) => (y.submittedAt ?? '').localeCompare(x.submittedAt ?? ''))[0]
  if (!latest) return null
  const s = score(latest)
  return {
    attemptId: latest.id,
    submittedAt: latest.submittedAt ?? '',
    skills: s.skills.map(({ skill, cefr, pending }) => ({ skill, cefr, pending })),
    weakTopics: s.diagnosis.weakTopics,
    vocabLevel: s.diagnosis.vocabLevel,
  }
}

// ---------------------------------------------------------------------------
// Handler
// ---------------------------------------------------------------------------

export const testsTakingHandlers: RequestHandler[] = [
  http.get(`${API}/placement`, ({ request }) => {
    const me = callerId(request)
    const open = openPlacementAttempt(me)
    const url = new URL(request.url)
    const goalType = url.searchParams.get('goalType')
    const selfLevel = url.searchParams.get('selfLevel')
    const tailored = Boolean(placement.available && (goalType || selfLevel))
    const info: PlacementInfo = {
      available: placement.available,
      testTitle: placement.available ? MOCK_PAPER.title : null,
      description: placement.available ? MOCK_PAPER.description : null,
      durationMinutes: placement.available
        ? tailored
          ? 16
          : MOCK_PAPER.durationMinutes
        : null,
      questionCount: placement.available ? (tailored ? 8 : ALL_QUESTIONS.length) : null,
      totalQuestionCount: placement.available ? ALL_QUESTIONS.length : null,
      tailored,
      matchedAimTest: false,
      canStart: placement.available && (placement.canStart || placement.retakeGranted.has(me)),
      nextAllowedAt: placement.retakeGranted.has(me) ? null : placement.nextAllowedAt,
      lastAttemptId: placement.lastAttemptId,
      inProgressAttemptId: open?.id ?? null,
    }
    return HttpResponse.json(info)
  }),

  http.post(`${API}/placement/attempts`, async ({ request }) => {
    const me = callerId(request)
    if (!placement.available) {
      return problem(404, 'PLACEMENT_UNAVAILABLE', 'Hiện chưa có bài test thử trình độ.')
    }
    const open = openPlacementAttempt(me)
    if (open) return HttpResponse.json(viewOf(open))
    if (!placement.canStart && !placement.retakeGranted.has(me)) {
      return problem(409, 'RETAKE_NOT_YET', 'Bạn chưa thể làm lại bài test lúc này.', {
        nextAllowedAt: placement.nextAllowedAt,
      })
    }
    const body = (await request.json().catch(() => null)) as PlacementStartRequest | null
    const aim: PlacementAim | null =
      body && (body.goalType || body.targetCefr || body.targetLabel || body.selfLevel)
        ? {
            goalType: body.goalType ?? null,
            targetCefr: body.targetCefr ?? null,
            targetLabel: body.targetLabel ?? null,
            selfLevel: body.selfLevel ?? null,
            weeklyHours: body.weeklyHours ?? null,
          }
        : null
    const a = newAttempt({ id: `att-${++seq}`, studentId: me, aim })
    attempts[a.id] = a
    return HttpResponse.json(viewOf(a), { status: 201 })
  }),

  http.get(`${API}/attempts/:id`, ({ params, request }) => {
    const a = attempts[String(params.id)]
    if (!a) return problem(404, 'NOT_FOUND', 'Không tìm thấy lượt làm.')
    const me = callerId(request)
    if (me !== a.studentId) return HttpResponse.json(gradingView(a, me))
    return HttpResponse.json(isClosed(a) ? resultOf(a) : viewOf(a))
  }),

  http.put(`${API}/attempts/:id/answers/:questionId`, async ({ params, request }) => {
    const a = attempts[String(params.id)]
    if (!a) return problem(404, 'NOT_FOUND', 'Không tìm thấy lượt làm.')
    if (isClosed(a)) return problem(409, 'ATTEMPT_CLOSED', 'Lượt làm bài đã nộp hoặc đã hết giờ.')
    const body = (await request.json()) as { selectedOptionIds?: string[]; textAnswer?: string }
    a.answers[String(params.questionId)] = {
      selectedOptionIds: body.selectedOptionIds ?? null,
      textAnswer: body.textAnswer ?? null,
    }
    return new HttpResponse(null, { status: 204 })
  }),

  http.put(
    `${API}/attempts/:id/questions/:questionId/unknown-words`,
    async ({ params, request }) => {
      const a = attempts[String(params.id)]
      if (!a || callerId(request) !== a.studentId) {
        return problem(404, 'NOT_FOUND', 'Không tìm thấy lượt làm.')
      }
      const questionId = String(params.questionId)
      if (!QUESTION[questionId]) return problem(404, 'NOT_FOUND', 'Không tìm thấy câu hỏi.')
      const body = (await request.json()) as { words?: unknown }
      const words = Array.isArray(body.words) ? body.words.map(String) : []
      if (words.length > MAX_WORDS || words.some((w) => w.length > 64)) {
        return problem(400, 'VALIDATION_FAILED', 'Tối đa 50 từ, mỗi từ không quá 64 ký tự.')
      }
      const normalized = [...new Set(words.map((w) => w.toLowerCase()))]
      if (normalized.length) a.unknownWords[questionId] = normalized
      else delete a.unknownWords[questionId]
      return HttpResponse.json({
        words: normalized.map((word) => ({ word, cefr: wordCefr(word) })),
        vocabLevel: vocabLevelOf(a),
      })
    },
  ),

  http.post(`${API}/attempts/:id/submit`, ({ params }) => {
    const a = attempts[String(params.id)]
    if (!a) return problem(404, 'NOT_FOUND', 'Không tìm thấy lượt làm.')
    if (isClosed(a)) return problem(409, 'ATTEMPT_CLOSED', 'Lượt làm bài đã nộp hoặc đã hết giờ.')
    submit(a)
    return HttpResponse.json(resultOf(a))
  }),

  http.post(`${API}/attempts/:id/groups/:groupId/play`, ({ params }) => {
    const a = attempts[String(params.id)]
    const group = MOCK_PAPER.groups.find((g) => g.id === params.groupId)
    if (!a || !group) return problem(404, 'NOT_FOUND', 'Không tìm thấy.')
    if (isClosed(a)) return problem(409, 'ATTEMPT_CLOSED', 'Lượt làm bài đã nộp hoặc đã hết giờ.')
    const plays = a.plays[group.id] ?? 0
    if (group.maxPlays != null && plays >= group.maxPlays) {
      return problem(409, 'PLAY_LIMIT_REACHED', 'Bạn đã nghe hết số lần cho phép.')
    }
    a.plays[group.id] = plays + 1
    return HttpResponse.json({ plays: plays + 1, maxPlays: group.maxPlays })
  }),

  http.post(`${API}/attempts/:id/audio-issue`, ({ params }) => {
    const a = attempts[String(params.id)]
    if (!a) return problem(404, 'NOT_FOUND', 'Không tìm thấy lượt làm.')
    a.audioIssueReported = true
    return new HttpResponse(null, { status: 204 })
  }),

  http.get(`${API}/me/attempts`, ({ request }) => {
    const me = callerId(request)
    const source = new URL(request.url).searchParams.get('source')
    const list: MyAttempt[] = Object.values(attempts)
      .filter((a) => a.studentId === me && (!source || a.source === source))
      .map((a) => ({
        id: a.id,
        source: a.source,
        testTitle: MOCK_PAPER.title,
        status: a.status,
        startedAt: a.startedAt,
        submittedAt: a.submittedAt,
        overallCefr: a.submittedAt ? score(a).overallCefr : null,
        score10: null,
      }))
    return HttpResponse.json(list)
  }),

  http.get(`${API}/grading/attempts`, ({ request }) => {
    const me = callerId(request)
    const url = new URL(request.url)
    const status = url.searchParams.get('status') ?? 'AWAITING_GRADING'
    const source = url.searchParams.get('source')
    const isTeacher = me in TEACHER_NAMES
    const list = Object.values(attempts)
      .filter((a) => a.status === status && (!source || a.source === source))
      .filter((a) => !isTeacher || a.graderId === me)
      .map(gradingItem)
    return HttpResponse.json(list)
  }),

  http.put(`${API}/attempts/:id/grader`, async ({ params, request }) => {
    const a = attempts[String(params.id)]
    if (!a) return problem(404, 'NOT_FOUND', 'Không tìm thấy lượt làm.')
    if (callerId(request) in TEACHER_NAMES) return problem(403, 'FORBIDDEN', 'Không có quyền.')
    const body = (await request.json()) as { teacherId: string }
    a.graderId = body.teacherId
    return new HttpResponse(null, { status: 204 })
  }),

  http.put(`${API}/attempts/:id/answers/:questionId/grade`, async ({ params, request }) => {
    const a = attempts[String(params.id)]
    const question = QUESTION[String(params.questionId)]
    if (!a || !question) return problem(404, 'NOT_FOUND', 'Không tìm thấy.')
    const body = (await request.json()) as { points: number; comment?: string }
    if (!(body.points >= 0 && body.points <= question.points)) {
      return problem(422, 'POINTS_OUT_OF_RANGE', 'Điểm nằm ngoài khoảng cho phép của câu hỏi.')
    }
    a.grades[question.id] = { points: body.points, comment: body.comment?.trim() || null }
    if (ALL_QUESTIONS.filter((x) => x.type === 'ESSAY').every((x) => a.grades[x.id])) {
      a.status = 'COMPLETED'
    }
    return new HttpResponse(null, { status: 204 })
  }),

  http.post(`${API}/students/:id/placement-retake`, ({ params, request }) => {
    if (callerId(request) !== ADMIN_ID && callerId(request) in TEACHER_NAMES) {
      return problem(403, 'FORBIDDEN', 'Không có quyền.')
    }
    placement.retakeGranted.add(String(params.id))
    return new HttpResponse(null, { status: 204 })
  }),

  http.get(`${API}/students/:id/proficiency`, ({ params }) =>
    HttpResponse.json({
      current: null,
      history: [],
      needsConsulting: true,
      preliminary: preliminaryFor(String(params.id)),
    }),
  ),
]
