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
/** Mức kết quả làm bài: thêm "Dưới A1" khi không đạt A1 (FR-S17, bổ sung 2026-11-25). */
export type CefrResult = Cefr | 'BELOW_A1'
/** Mức của một từ theo danh sách CEFR-J; từ không có trong danh sách là "trên B2" (R-21). */
export type WordCefr = Cefr | 'ABOVE_B2'
/** Mức từ vựng ước lượng của lượt làm (FR-S31c). */
export type VocabLevel = Cefr | 'BELOW_A1' | 'ABOVE_B2'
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
  /** Tên gói của ghi danh chờ thanh toán (vẫn có khi gói đã thôi mở bán). */
  pendingPackageName?: string | null
}

export interface OfferingDiscountTier {
  months: number
  discountPercent: number
  sessions: number
  validityDays: number
  listPriceVnd: number
  finalPriceVnd: number
}

export interface Offering {
  packageId: string
  courseId?: string
  courseName: string
  packageName: string
  sessions: number
  sessionMinutes: number
  validityDays: number
  priceVnd: number
  discountTiers?: OfferingDiscountTier[]
}

export interface PublicCourse {
  id: string
  name: string
  description?: string | null
}

export interface PublicOfferingsResponse {
  courses: PublicCourse[]
  offerings: Offering[]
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
  durationMonths?: number
  version: number
}

export type ConsultationStatus = 'NEW' | 'CONTACTED' | 'CLOSED'

export interface ConsultationRequest {
  id: string
  studentId: string
  /** Chỉ có ở danh sách của giáo vụ. */
  studentName?: string
  studentEmail?: string
  /** Chỉ có ở danh sách của giáo vụ: người gửi đã ẩn danh, ghi chú xử lý mới không được lưu. */
  studentAnonymized?: boolean
  phone: string
  preferredTime: string | null
  note: string | null
  status: ConsultationStatus
  /** Chỉ có ở danh sách của giáo vụ (`GET /me/consultation-requests` không trả ghi chú xử lý). */
  handledBy?: string | null
  handledAt: string | null
  /** Chỉ có ở danh sách của giáo vụ. */
  handlerNote?: string | null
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
  /** Nhãn chẩn đoán (FR-S29): bắt buộc khi xuất bản bài Test đầu vào/Cả hai. */
  level?: Cefr | null
  knowledge?: TestKnowledge | null
  topicIds?: string[]
}

/** Loại kiến thức của câu: Ngữ pháp / Từ vựng / Hiểu nghĩa (FR-S29). */
export type TestKnowledge = 'GRAMMAR' | 'VOCAB' | 'COMPREHENSION'

/** Chủ đề trong danh mục chung (`GET /test-topics`). */
export interface TestTopic {
  id: string
  name: string
  active: boolean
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
  /** T246: tên bài. GET luôn trả; PUT bắt buộc (không rỗng, tối đa 200 ký tự), lưu là đổi tên. */
  title?: string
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
  cefr: CefrResult | null
}

/** Mức CEFR theo cùng Diagnosis như kết quả thật (T248): có thể là `BELOW_A1`. */
export interface PreviewScoreResult {
  skills: SkillResult[]
  overallCefr: CefrResult | null
  score: number
  maxScore: number
  answers: { questionId: string; points: number | null }[]
}

export interface AudioUpload {
  assetId: string
  contentType: string
  sizeBytes: number
}

export type PlacementGoalType = 'IELTS' | 'TOEIC' | 'COMMUNICATION' | 'BUSINESS' | 'KIDS' | 'OTHER'

export type SelfAssessedLevel =
  'BEGINNER' | 'ELEMENTARY' | 'INTERMEDIATE' | 'UPPER_INTERMEDIATE' | 'ADVANCED'

export interface PlacementAim {
  goalType: PlacementGoalType | null
  targetCefr: string | null
  targetLabel: string | null
  selfLevel: SelfAssessedLevel | null
  weeklyHours: number | null
}

export interface PlacementStartRequest {
  goalType?: PlacementGoalType
  targetCefr?: string
  targetLabel?: string
  selfLevel?: SelfAssessedLevel
  weeklyHours?: number
  deadline?: string
}

export interface PlacementAimTest {
  goalType: PlacementGoalType
  testId: string
  testTitle: string | null
}

export interface PlacementSetting {
  testId: string | null
  testTitle: string | null
  aimTests?: PlacementAimTest[]
}

export interface PlacementCurrentGoal {
  type: PlacementGoalType
  target: string
  deadline: string | null
}

// learning — làm bài
export interface PlacementInfo {
  available: boolean
  testTitle: string | null
  /** Hướng dẫn/mô tả của bài công khai (review B3b F6). */
  description?: string | null
  durationMinutes: number | null
  questionCount: number | null
  canStart: boolean
  nextAllowedAt: string | null
  lastAttemptId: string | null
  inProgressAttemptId: string | null
  totalQuestionCount?: number | null
  tailored?: boolean
  matchedAimTest?: boolean
  currentGoal?: PlacementCurrentGoal | null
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
  /** Từ đã đánh dấu theo câu (FR-S30); câu chưa đánh dấu thì không có khóa. */
  unknownWords?: Record<string, string[]>
  /** Đã báo lỗi âm thanh trong lượt này. */
  audioIssueReported?: boolean
  /** Mục tiêu học viên chọn trước khi làm test đầu vào. */
  aim?: PlacementAim | null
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

/** Từ đã đánh dấu kèm mức (FR-S30). */
export interface UnknownWord {
  word: string
  cefr: WordCefr
}

/** Trả về của `PUT /attempts/{id}/questions/{questionId}/unknown-words`; không có thông tin đúng/sai. */
export interface UnknownWordsResult {
  words: UnknownWord[]
  vocabLevel: VocabLevel | null
}

export interface KnowledgeResult {
  knowledge: TestKnowledge
  earned: number
  max: number
}

export interface WeakTopic {
  topicId: string
  name: string
  wrong: number
  total: number
}

/** Phần chẩn đoán của lượt PLACEMENT (FR-S31); không chứa đáp án đúng. */
export interface Diagnosis {
  knowledge: KnowledgeResult[]
  weakTopics: WeakTopic[]
  vocabLevel: VocabLevel | null
  /** null khi bài không có câu loại Từ vựng (backend không trả tỷ lệ). */
  vocabCorrect: { earned: number; max: number } | null
  unknownWords: UnknownWord[]
}

/** Kết quả cho người làm (contract "Kết quả cho người làm", sửa 2026-11-25). */
export interface AttemptResult {
  /**
   * Bốn trường sau không có trong bảng contract nhưng backend có trả (`ResultView`, đã đối chiếu
   * ở T147): id, nguồn, tên bài và đề (không đáp án) để hiện bài làm và đánh dấu từ sau khi nộp.
   */
  id?: string
  source?: AttemptSource
  testTitle?: string
  paper?: PaperView
  status: Exclude<AttemptStatus, 'IN_PROGRESS'>
  submittedAt: string
  late: boolean
  skills: SkillResult[]
  overallCefr: CefrResult | null
  score: number
  maxScore: number
  score10: number | null
  answers: AttemptAnswerResult[]
  /** Chỉ lượt PLACEMENT. */
  diagnosis?: Diagnosis | null
  /** Từ đã đánh dấu theo câu, như khi lượt còn mở (backend trả, đối chiếu T147). */
  unknownWords?: Record<string, string[]>
  /** Mục tiêu (aim) học viên chọn trước khi làm test đầu vào. */
  aim?: PlacementAim | null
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
  overallCefr: CefrResult | null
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
  /** Tên giáo viên được giao chấm (backend trả, đối chiếu T147). */
  graderName?: string | null
  pendingQuestions: number
  status: AttemptStatus
  /** Người làm đã báo lỗi âm thanh (S-US3.6; backend trả, đối chiếu T147). */
  audioIssueReported?: boolean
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
  /** Người làm đã báo lỗi âm thanh (S-US3.4 AC3; backend trả, đối chiếu T147). */
  audioIssueReported?: boolean
  essays: GradingQuestion[]
  /**
   * Kết quả đã chấm như của người làm (không đáp án đúng với PLACEMENT); null khi lượt còn mở.
   * Backend trả từ U5 (review B3b F3).
   */
  result?: AttemptResult | null
}

/**
 * Lần giao bài (`POST/GET /test-assignments`, `GET /me/test-assignments`). Bốn trường cuối lấy từ
 * lượt làm của lần giao (nếu có): `late`, `score10` (null khi còn câu tự luận chờ chấm).
 */
export interface TestAssignment {
  id: string
  testId: string
  testTitle: string
  versionId: string
  studentId: string
  assignedBy: string
  assignedByName: string | null
  dueAt: string | null
  revealAnswers: boolean
  cancelledAt: string | null
  createdAt: string
  attemptId: string | null
  attemptStatus: AttemptStatus | null
  submittedAt: string | null
  late: boolean
  score10: number | null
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
  skills: { skill: TestSkill; cefr: CefrResult | null; pending: boolean }[]
  /** Bổ sung 2026-11-25 (FR-S31). */
  weakTopics?: WeakTopic[]
  vocabLevel?: VocabLevel | null
}

/** Phần tử `testResults` thêm vào `GET /students/{id}/progress`. */
export interface ProgressTestResult {
  assignmentId: string
  title: string
  submittedAt: string
  score10: number | null
  late: boolean
}
