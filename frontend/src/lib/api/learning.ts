import { api, ApiError } from './client'
import type { CefrLevel } from './catalog'
import type { CefrResult, TestKnowledge, TestSkill, VocabLevel, WordCefr } from './types'

export type AssessmentType = 'PLACEMENT' | 'PERIODIC'
export type GoalType = 'IELTS' | 'TOEIC' | 'COMMUNICATION' | 'BUSINESS' | 'KIDS' | 'OTHER'
export type GoalStatus = 'ACTIVE' | 'ACHIEVED' | 'DROPPED'
export type TopicStatus = 'PLANNED' | 'DONE'

export interface AssessmentItem {
  id: string
  studentId: string
  assessedBy: string
  assessedAt: string
  type: AssessmentType
  listening: CefrLevel
  speaking: CefrLevel
  reading: CefrLevel
  writing: CefrLevel
  grammarVocab: CefrLevel
  notes?: string | null
}

export interface ProficiencyDto {
  current?: AssessmentItem | null
  history: AssessmentItem[]
  needsConsulting: boolean
}

export interface GoalItem {
  id: string
  studentId: string
  type: GoalType
  target: string
  deadline?: string | null
  status: GoalStatus
  createdAt: string
}

export interface TopicItem {
  id: string
  position: number
  title: string
  objective?: string | null
  status: TopicStatus
}

export interface MilestoneItem {
  id: string
  position: number
  title: string
  targetDate?: string | null
  topics: TopicItem[]
}

/** Nguồn lộ trình: giáo viên tự lập (001) hay sinh từ test đầu vào (003). */
export type PathSource = 'TEACHER' | 'PLACEMENT'

export interface LearningPathDto {
  id: string
  studentId: string
  title: string
  status: 'ACTIVE' | 'ARCHIVED'
  milestones: MilestoneItem[]
  completionPercent: number
  version?: number
  // 003: nguồn và mốc duyệt/lưu trữ — FE hiện "Lập từ kết quả test đầu vào ngày …"
  source?: PathSource
  sourceSubmittedAt?: string | null
  approvedAt?: string | null
  approvedBy?: string | null
  archivedAt?: string | null
}

export interface RevisionItem {
  id: string
  changedBy: string
  reason: string
  summary: string
  changedAt: string
}

export interface SkillPoint {
  sessionId: string
  date: string // YYYY-MM-DD
  listening?: number | null
  speaking?: number | null
  reading?: number | null
  writing?: number | null
  grammarVocab?: number | null
}

export interface RecentReport {
  sessionId: string
  sessionEndsAt: string
  submittedAt: string
  comment?: string | null
}

/** Bài kiểm tra được giao đã chấm xong (002 FR-S26), mới nộp trước. */
export interface ProgressTestResultDto {
  assignmentId: string
  title: string
  submittedAt: string
  score10: number | null
  late: boolean
}

export interface ProgressDto {
  skillSeries: SkillPoint[]
  pathCompletion?: number | null
  recentReports: RecentReport[]
  testResults?: ProgressTestResultDto[]
}

export function fetchProgress(studentId: string): Promise<ProgressDto> {
  return api<ProgressDto>(`/students/${studentId}/progress`)
}

export function fetchProficiency(studentId: string): Promise<ProficiencyDto> {
  return api<ProficiencyDto>(`/students/${studentId}/proficiency`)
}

export function createAssessment(
  studentId: string,
  data: {
    type: AssessmentType
    listening: CefrLevel
    speaking: CefrLevel
    reading: CefrLevel
    writing: CefrLevel
    grammarVocab: CefrLevel
    notes?: string
  },
): Promise<AssessmentItem> {
  return api<AssessmentItem>(`/students/${studentId}/assessments`, {
    method: 'POST',
    body: data,
  })
}

export function fetchGoals(studentId: string): Promise<GoalItem[]> {
  return api<GoalItem[]>(`/students/${studentId}/goals`)
}

export function createGoal(
  studentId: string,
  data: {
    type: GoalType
    target: string
    deadline?: string
  },
): Promise<GoalItem> {
  return api<GoalItem>(`/students/${studentId}/goals`, {
    method: 'POST',
    body: data,
  })
}

export function updateGoal(
  studentId: string,
  goalId: string,
  data: {
    status?: GoalStatus
    deadline?: string
  },
): Promise<GoalItem> {
  return api<GoalItem>(`/students/${studentId}/goals/${goalId}`, {
    method: 'PUT',
    body: data,
  })
}

/** Chưa có lộ trình (hoặc không được xem) thì backend trả 404; trả về null thay vì lỗi. */
export async function fetchLearningPath(studentId: string): Promise<LearningPathDto | null> {
  try {
    return await api<LearningPathDto>(`/students/${studentId}/learning-path`)
  } catch (err) {
    if (err instanceof ApiError && err.status === 404) return null
    throw err
  }
}

export function createLearningPath(
  studentId: string,
  data: {
    title: string
    milestones: {
      title: string
      targetDate?: string
      topics: { title: string; objective?: string }[]
    }[]
  },
): Promise<LearningPathDto> {
  return api<LearningPathDto>(`/students/${studentId}/learning-path`, {
    method: 'POST',
    body: data,
  })
}

export function updateLearningPath(
  pathId: string,
  data: {
    title: string
    milestones: {
      id?: string
      title: string
      targetDate?: string
      topics: { id?: string; title: string; objective?: string; status?: TopicStatus }[]
    }[]
    reason: string
    version: number
  },
): Promise<LearningPathDto> {
  return api<LearningPathDto>(`/learning-paths/${pathId}`, {
    method: 'PUT',
    body: data,
  })
}

export function fetchPathRevisions(pathId: string): Promise<RevisionItem[]> {
  return api<RevisionItem[]>(`/learning-paths/${pathId}/revisions`)
}

// ---------------------------------------------------------------------------
// 003 — bản nháp lộ trình sinh theo luật từ test đầu vào (contracts/rest-api.md của 003)
// ---------------------------------------------------------------------------

/** Bản chụp chẩn đoán lúc sinh bản nháp; không có đề, đáp án hay câu trả lời (FR-P11). */
export interface DiagnosisSnapshot {
  attemptId: string
  submittedAt: string
  overallCefr: CefrResult
  skills: { skill: TestSkill; cefr: CefrResult | null; earned: number; max: number }[]
  /** Kỹ năng bài test không có câu nào → "Chưa đánh giá". */
  notAssessed: TestSkill[]
  knowledge: { knowledge: TestKnowledge; earned: number; max: number }[]
  weakTopics: { topicId: string; name: string; wrong: number; total: number }[]
  vocabLevel: VocabLevel | null
  unknownWords: { word: string; level: WordCefr }[]
}

export interface DraftDto {
  id: string
  studentId: string
  title: string
  version: number
  /** Lúc sinh (createdAt). */
  generatedAt: string
  /** null = hệ thống tự sinh; id người bấm "Sinh lại". */
  generatedBy: string | null
  sourceAttemptId: string
  diagnosis: DiagnosisSnapshot
  milestones: LearningPathDto['milestones']
}

export interface DraftState {
  draft: DraftDto | null
  /** null → nút "Sinh lại" vô hiệu (chưa có kết quả test đầu vào đã chấm xong). */
  latestPlacement: { attemptId: string; submittedAt: string } | null
  /** true → duyệt cần lý do (lộ trình cũ sẽ được lưu trữ). */
  hasActivePath: boolean
}

export interface DraftListItem {
  studentId: string
  pathId: string
  generatedAt: string
}

/** Cây lộ trình gửi lên khi sửa bản nháp — như PUT lộ trình 001 nhưng không có lý do. */
export interface PathSpecInput {
  title: string
  milestones: {
    id?: string
    title: string
    targetDate?: string | null
    status?: 'PLANNED' | 'IN_PROGRESS' | 'DONE'
    topics: { id?: string; title: string; objective?: string | null }[]
  }[]
}

/** Giáo vụ / giáo viên phụ trách; người khác nhận 404. */
export function fetchPathDraft(studentId: string): Promise<DraftState> {
  return api<DraftState>(`/students/${studentId}/path-draft`)
}

/** 409 PATH_DRAFT_EXISTS khi đang có nháp và `replace=false`; 422 NO_PLACEMENT_RESULT. */
export function regeneratePathDraft(studentId: string, replace: boolean): Promise<DraftDto> {
  return api<DraftDto>(`/students/${studentId}/path-draft`, {
    method: 'POST',
    body: { replace },
  })
}

/** Lưu nháp không cần lý do; 409 CONCURRENT_MODIFICATION hoặc 404 khi nháp đã đổi/bị thay. */
export function updatePathDraft(
  pathId: string,
  spec: PathSpecInput,
  version: number,
): Promise<DraftDto> {
  return api<DraftDto>(`/path-drafts/${pathId}`, {
    method: 'PUT',
    body: { spec, version },
  })
}

/** Duyệt → lộ trình đang dùng; `reason` bắt buộc khi đã có lộ trình (lộ trình cũ được lưu trữ). */
export function approvePathDraft(
  pathId: string,
  version: number,
  reason?: string,
): Promise<LearningPathDto> {
  return api<LearningPathDto>(`/path-drafts/${pathId}/approve`, {
    method: 'POST',
    body: reason === undefined ? { version } : { version, reason },
  })
}

export function discardPathDraft(pathId: string, version: number): Promise<void> {
  return api<void>(`/path-drafts/${pathId}?version=${version}`, { method: 'DELETE' })
}

/** Nháp chờ duyệt: giáo vụ thấy tất cả, giáo viên thấy học viên mình phụ trách (FR-P17). */
export function fetchPathDrafts(): Promise<DraftListItem[]> {
  return api<DraftListItem[]>('/path-drafts')
}

/** Lộ trình đã lưu trữ, mới lưu trữ trước; học viên xem được của mình. */
export function fetchArchivedPaths(studentId: string): Promise<LearningPathDto[]> {
  return api<LearningPathDto[]>(`/students/${studentId}/learning-paths/archived`)
}

export interface SessionFeedbackItem {
  sessionId: string
  studentId: string
  teacherId: string
  stars: number
  comment?: string | null
  createdAt: string
}

export function fetchMyFeedback(): Promise<SessionFeedbackItem[]> {
  return api<SessionFeedbackItem[]>('/session-feedback/mine')
}

export function fetchSessionFeedback(sessionId: string): Promise<SessionFeedbackItem> {
  return api<SessionFeedbackItem>(`/sessions/${sessionId}/feedback`)
}

export function submitSessionFeedback(
  sessionId: string,
  stars: number,
  comment?: string,
): Promise<SessionFeedbackItem> {
  return api<SessionFeedbackItem>(`/sessions/${sessionId}/feedback`, {
    method: 'POST',
    body: { stars, comment },
  })
}

export type AssignmentStatus = 'PENDING' | 'SUBMITTED' | 'GRADED'

export interface AssignmentSubmission {
  textAnswer: string
  submittedAt: string
  late: boolean
  score?: number | null
  feedback?: string | null
  gradedBy?: string | null
  gradedAt?: string | null
}

export interface AssignmentItem {
  id: string
  sessionId: string
  studentId: string
  teacherId: string
  title: string
  instructions?: string | null
  dueAt?: string | null
  status: AssignmentStatus
  submission?: AssignmentSubmission | null
}

export function fetchAssignments(params?: {
  studentId?: string
  status?: AssignmentStatus
}): Promise<AssignmentItem[]> {
  const query = new URLSearchParams()
  if (params?.studentId) query.set('studentId', params.studentId)
  if (params?.status) query.set('status', params.status)
  const suffix = query.toString() ? `?${query.toString()}` : ''
  return api<AssignmentItem[]>(`/assignments${suffix}`)
}

export function submitAssignment(id: string, textAnswer: string): Promise<AssignmentItem> {
  return api<AssignmentItem>(`/assignments/${id}/submission`, {
    method: 'PUT',
    body: { textAnswer },
  })
}

export function gradeAssignment(
  id: string,
  score: number,
  feedback?: string,
): Promise<AssignmentItem> {
  return api<AssignmentItem>(`/assignments/${id}/grade`, {
    method: 'POST',
    body: { score, feedback },
  })
}

export type ReportStatus = 'PENDING' | 'SUBMITTED' | 'CLOSED'

export interface ReportScores {
  listening?: number | null
  speaking?: number | null
  reading?: number | null
  writing?: number | null
  grammarVocab?: number | null
}

export interface ReportListItem {
  sessionId: string
  teacherId: string
  teacherName?: string | null
  studentId: string
  studentName?: string | null
  status: ReportStatus
  sessionEndsAt: string
  dueAt: string
  overdue: boolean
  onTime?: boolean | null
}

export interface SessionReportDto {
  id: string
  sessionId: string
  teacherId: string
  studentId: string
  status: ReportStatus
  sessionEndsAt: string
  dueAt: string
  overdue: boolean
  onTime?: boolean | null
  taughtTopicIds: string[]
  scores?: ReportScores | null
  comment?: string | null
  submittedAt?: string | null
  /** Giáo viên của buổi còn phụ trách học viên; không thì phiếu không chọn chủ đề (T148). */
  teacherAssigned: boolean
  closeReason?: string | null
  closedAt?: string | null
}

export interface SubmitReportRequest {
  taughtTopicIds: string[]
  completedTopicIds: string[]
  scores: ReportScores
  comment: string
  assignments: { title: string; instructions?: string; dueAt?: string }[]
}

export function fetchSessionReports(status?: ReportStatus): Promise<ReportListItem[]> {
  const query = status ? `?status=${status}` : ''
  return api<ReportListItem[]>(`/session-reports${query}`)
}

/** Giáo vụ đóng phiếu treo của giáo viên không còn phụ trách học viên (T148). */
export function closeSessionReport(sessionId: string, reason: string): Promise<SessionReportDto> {
  return api<SessionReportDto>(`/sessions/${sessionId}/report/close`, {
    method: 'POST',
    body: { reason },
  })
}

export function fetchSessionReport(sessionId: string): Promise<SessionReportDto> {
  return api<SessionReportDto>(`/sessions/${sessionId}/report`)
}

export function submitSessionReport(
  sessionId: string,
  data: SubmitReportRequest,
): Promise<SessionReportDto> {
  return api<SessionReportDto>(`/sessions/${sessionId}/report`, {
    method: 'PUT',
    body: data,
  })
}
