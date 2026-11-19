// Type viết tay theo contracts/rest-api.md cho tới khi `npm run gen:api` sinh schema.d.ts từ OpenAPI.

export type Role = 'ADMIN' | 'TEACHER' | 'STUDENT'
export type UserStatus =
  'PENDING_EMAIL_VERIFICATION' | 'AWAITING_GUARDIAN_CONSENT' | 'INVITED' | 'ACTIVE' | 'INACTIVE'
/** Nguồn tài khoản: giáo vụ tạo (ADMIN) hay tự đăng ký (SELF) — 002 FR-S06. */
export type SignupSource = 'ADMIN' | 'SELF'

export interface UserSummary {
  id: string
  email: string
  fullName: string
  role: Role
  timezone: string
}

export interface TokenResponse {
  accessToken: string
  user: UserSummary
}

export interface Me {
  id: string
  email: string
  fullName: string
  phone: string | null
  role: Role
  status: UserStatus
  timezone: string
  consentRequired: boolean
  currentPolicyVersion: string
  /** 002 FR-S05; backend 001 chưa trả nên để tùy chọn. */
  signupSource?: SignupSource
}

export interface ProblemDetail {
  status: number
  title?: string
  detail?: string
  code?: string
  errors?: { field: string; message: string }[]
}

// ---------------------------------------------------------------------------
// 002 — tự đăng ký, test thử trình độ, công cụ soạn bài kiểm tra (contracts/rest-api.md của 002)
// ---------------------------------------------------------------------------

export type Cefr = 'A1' | 'A2' | 'B1' | 'B2' | 'C1' | 'C2'
export type TestSkill = 'LISTENING' | 'SPEAKING' | 'READING' | 'WRITING' | 'GRAMMAR_VOCAB'

// identity
export interface RegisterRequest {
  fullName: string
  email: string
  dateOfBirth: string // YYYY-MM-DD
  password: string
  phone?: string
  acceptedPolicyVersion: string
  timezone: string
}

export interface VerifyEmailResponse {
  status: 'ACTIVE' | 'AWAITING_GUARDIAN_CONSENT'
}

// catalog
export interface StudentStatus {
  /** Chưa có ghi danh nào từng được kích hoạt (R-01). */
  prospect: boolean
  pendingSelfEnrollmentId: string | null
}

export interface Offering {
  packageId: string
  courseName: string
  packageName: string
  sessions: number
  sessionMinutes: number
  validityDays: number
  priceVnd: number
}

export interface PaymentInstructions {
  text: string
}

export type EnrollmentSource = 'ADMIN' | 'SELF'

export interface EnrollmentDto {
  id: string
  studentId: string
  /** null với ghi danh tự đăng ký chưa phân công giáo viên. */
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
  status: 'PENDING_PAYMENT' | 'ACTIVE' | 'COMPLETED' | 'EXPIRED' | 'CANCELLED'
  source: EnrollmentSource
  version: number
}

export type ConsultationStatus = 'NEW' | 'CONTACTED' | 'CLOSED'

export interface ConsultationRequest {
  id: string
  studentId: string
  /** Chỉ có ở danh sách của giáo vụ. */
  studentName?: string
  studentEmail?: string
  phone: string
  preferredTime: string | null
  note: string | null
  status: ConsultationStatus
  handledBy: string | null
  handledAt: string | null
  handlerNote: string | null
  createdAt: string
}

export interface CreateConsultationRequest {
  phone: string
  preferredTime?: string
  note?: string
}

// learning — soạn bài
export type TestPurpose = 'PLACEMENT' | 'TEACHING' | 'BOTH'
export type TestScope = 'LIBRARY' | 'PRIVATE'
export type TestStatus = 'DRAFT' | 'PUBLISHED' | 'UNPUBLISHED'
export type TestGroupKind = 'SINGLE' | 'LISTENING' | 'READING'
export type TestQuestionType = 'SINGLE_CHOICE' | 'MULTI_CHOICE' | 'ESSAY'

export interface TestSummary {
  id: string
  title: string
  purpose: TestPurpose
  scope: TestScope
  status: TestStatus
  ownerId: string
  ownerName?: string
  currentVersionNumber: number | null
  hasDraft: boolean
  updatedAt: string
}

export interface TestVersionSummary {
  id: string
  number: number
  publishedAt: string | null
}

export interface TestDetail extends TestSummary {
  versions: TestVersionSummary[]
}

export interface TestDraftOption {
  id?: string
  text: string
  correct: boolean
}

export interface TestDraftQuestion {
  id?: string
  type: TestQuestionType
  prompt: string
  skill: TestSkill
  points: number
  explanation?: string | null
  rubric?: string | null
  wordLimit?: number | null
  options: TestDraftOption[]
}

export interface TestDraftGroup {
  id?: string
  kind: TestGroupKind
  passage?: string | null
  audioAssetId?: string | null
  maxPlays?: number | null
  questions: TestDraftQuestion[]
}

/** Thân `PUT /tests/{id}/draft` và kết quả `GET /tests/{id}/draft`; thứ tự theo vị trí trong mảng. */
export interface TestDraft {
  description: string | null
  durationMinutes: number | null
  /** Cận dưới (%) của A2, B1, B2, C1, C2; tăng dần. */
  cefrBands: number[]
  shuffleOptions: boolean
  groups: TestDraftGroup[]
}

export interface ValidationIssue {
  path: string
  code: string
  message: string
}

export interface DraftSaveResult {
  savedAt: string
  issues: ValidationIssue[]
}

/** Đề cho người làm: không có `correct`, `explanation`, `rubric` (SC-S05). */
export interface PaperOption {
  id: string
  text: string
}

export interface PaperQuestion {
  id: string
  type: TestQuestionType
  prompt: string
  skill: TestSkill
  points: number
  wordLimit: number | null
  options: PaperOption[]
}

export interface PaperGroup {
  id: string
  kind: TestGroupKind
  passage: string | null
  audioAssetId: string | null
  maxPlays: number | null
  questions: PaperQuestion[]
}

export interface PaperView {
  title: string
  description: string | null
  durationMinutes: number | null
  groups: PaperGroup[]
}

export interface AnswerInput {
  questionId: string
  selectedOptionIds?: string[]
  textAnswer?: string
}

export interface SkillResult {
  skill: TestSkill
  earned: number
  max: number
  pending: boolean
  cefr: Cefr | null
}

export interface PreviewScoreResult {
  skills: SkillResult[]
  overallCefr: Cefr | null
  score: number
  maxScore: number
  answers: { questionId: string; points: number | null }[]
}

export interface AudioUpload {
  assetId: string
  contentType: string
  sizeBytes: number
}

export interface PlacementSetting {
  testId: string | null
  testTitle: string | null
}

// learning — làm bài
export interface PlacementInfo {
  available: boolean
  testTitle: string | null
  durationMinutes: number | null
  questionCount: number | null
  canStart: boolean
  nextAllowedAt: string | null
  lastAttemptId: string | null
  inProgressAttemptId: string | null
}

export type AttemptSource = 'PLACEMENT' | 'ASSIGNMENT'
export type AttemptStatus = 'IN_PROGRESS' | 'AWAITING_GRADING' | 'COMPLETED'

export interface SavedAnswer {
  questionId: string
  selectedOptionIds: string[] | null
  textAnswer: string | null
}

export interface AttemptPlay {
  groupId: string
  plays: number
  maxPlays: number | null
}

/** `GET /attempts/{id}` khi lượt còn mở (với chủ lượt làm). */
export interface AttemptView {
  id: string
  source: AttemptSource
  status: 'IN_PROGRESS'
  startedAt: string
  deadlineAt: string | null
  serverNow: string
  paper: PaperView
  answers: SavedAnswer[]
  plays: AttemptPlay[]
}

export interface AttemptAnswerResult {
  questionId: string
  yourAnswer: { selectedOptionIds: string[] | null; textAnswer: string | null }
  points: number | null
  graderComment: string | null
  /** Chỉ có khi ASSIGNMENT, revealAnswers=true và lượt làm COMPLETED. */
  correctOptionIds?: string[]
  explanation?: string
}

/** Kết quả cho người làm (contract "Kết quả cho người làm"). */
export interface AttemptResult {
  status: Exclude<AttemptStatus, 'IN_PROGRESS'>
  submittedAt: string
  late: boolean
  skills: SkillResult[]
  overallCefr: Cefr | null
  score: number
  maxScore: number
  score10: number | null
  answers: AttemptAnswerResult[]
}

export interface PlayResult {
  plays: number
  maxPlays: number | null
}

export interface MyAttempt {
  id: string
  source: AttemptSource
  testTitle: string
  status: AttemptStatus
  startedAt: string
  submittedAt: string | null
  overallCefr: Cefr | null
  score10: number | null
}

// learning — chấm và giao bài
export interface GradingItem {
  attemptId: string
  source: AttemptSource
  studentId: string
  studentName: string
  testTitle: string
  submittedAt: string
  graderId: string | null
  pendingQuestions: number
  status: AttemptStatus
}

export interface GradingQuestion {
  questionId: string
  prompt: string
  skill: TestSkill
  maxPoints: number
  rubric: string | null
  wordLimit: number | null
  textAnswer: string | null
  points: number | null
  comment: string | null
}

export interface GradingView {
  attemptId: string
  source: AttemptSource
  studentId: string
  studentName: string
  testTitle: string
  submittedAt: string
  status: AttemptStatus
  graderId: string | null
  essays: GradingQuestion[]
}

export interface TestAssignment {
  id: string
  testId: string
  testTitle: string
  versionId: string
  studentId: string
  assignedBy: string
  dueAt: string | null
  revealAnswers: boolean
  cancelledAt: string | null
  attemptId: string | null
  attemptStatus: AttemptStatus | null
  createdAt: string
}

export interface CreateTestAssignment {
  testId: string
  studentId: string
  dueAt?: string
  revealAnswers: boolean
}

/** Khối `preliminary` thêm vào `GET /students/{id}/proficiency`. */
export interface PreliminaryProficiency {
  attemptId: string
  submittedAt: string
  skills: { skill: TestSkill; cefr: Cefr | null; pending: boolean }[]
}

/** Phần tử `testResults` thêm vào `GET /students/{id}/progress`. */
export interface ProgressTestResult {
  assignmentId: string
  title: string
  submittedAt: string
  score10: number | null
  late: boolean
}
