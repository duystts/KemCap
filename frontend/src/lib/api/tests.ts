import { api, API_BASE_URL, ApiError, getAccessToken, refreshSession } from './client'
import type { ProficiencyDto, ProgressDto } from './learning'
import type {
  AnswerInput,
  AttemptResult,
  AttemptSource,
  AttemptStatus,
  AttemptView,
  AudioUpload,
  CreateTestAssignment,
  DraftSaveResult,
  GradingItem,
  GradingView,
  MyAttempt,
  PaperView,
  PlacementGoalType,
  PlacementInfo,
  PlacementSetting,
  PlacementStartRequest,
  PlayResult,
  PreliminaryProficiency,
  PreviewScoreResult,
  ProgressTestResult,
  SelfAssessedLevel,
  TestAssignment,
  TestDetail,
  TestDraft,
  TestPurpose,
  TestScope,
  TestStatus,
  TestSummary,
  TestTopic,
  UnknownWordsResult,
} from './types'

// Client cho nhóm "learning — soạn bài", "làm bài", "chấm và giao bài" (contracts/rest-api.md của 002).

function withQuery(path: string, params: Record<string, string | undefined>): string {
  const query = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value) query.set(key, value)
  }
  const qs = query.toString()
  return qs ? `${path}?${qs}` : path
}

// ---------------------------------------------------------------------------
// Soạn bài
// ---------------------------------------------------------------------------

export function listTests(params?: {
  purpose?: TestPurpose
  status?: TestStatus
  scope?: TestScope
  q?: string
}): Promise<TestSummary[]> {
  return api<TestSummary[]>(withQuery('/tests', { ...params }))
}

/** Giáo viên luôn tạo bài riêng và không chọn được mục đích PLACEMENT. */
export function createTest(data: { title: string; purpose: TestPurpose }): Promise<TestDetail> {
  return api<TestDetail>('/tests', { method: 'POST', body: data })
}

export function getTest(id: string): Promise<TestDetail> {
  return api<TestDetail>(`/tests/${id}`)
}

/** Toàn bộ bản nháp kể cả đáp án; chưa có nháp thì backend tạo từ bản hiện hành. */
export function getTestDraft(id: string): Promise<TestDraft> {
  return api<TestDraft>(`/tests/${id}/draft`)
}

export function saveTestDraft(id: string, draft: TestDraft): Promise<DraftSaveResult> {
  return api<DraftSaveResult>(`/tests/${id}/draft`, { method: 'PUT', body: draft })
}

/** 422 TEST_INVALID kèm `details.issues`. */
export function publishTest(id: string): Promise<TestDetail> {
  return api<TestDetail>(`/tests/${id}/publish`, { method: 'POST' })
}

export function unpublishTest(id: string): Promise<TestDetail> {
  return api<TestDetail>(`/tests/${id}/unpublish`, { method: 'POST' })
}

export function duplicateTest(id: string): Promise<TestDetail> {
  return api<TestDetail>(`/tests/${id}/duplicate`, { method: 'POST' })
}

export function deleteTest(id: string): Promise<void> {
  return api<void>(`/tests/${id}`, { method: 'DELETE' })
}

// ---------------------------------------------------------------------------
// Danh mục chủ đề câu hỏi (FR-S29): A, T đọc; chỉ A thêm/sửa; không có xóa
// ---------------------------------------------------------------------------

/** `active` bỏ trống → mọi chủ đề, kể cả đã ngừng dùng. */
export function listTestTopics(active?: boolean): Promise<TestTopic[]> {
  return api<TestTopic[]>(
    withQuery('/test-topics', { active: active === undefined ? undefined : String(active) }),
  )
}

/** 409 TOPIC_NAME_TAKEN khi trùng tên (không phân biệt hoa thường). */
export function createTestTopic(name: string): Promise<TestTopic> {
  return api<TestTopic>('/test-topics', { method: 'POST', body: { name } })
}

export function updateTestTopic(
  id: string,
  patch: { name?: string; active?: boolean },
): Promise<TestTopic> {
  return api<TestTopic>(`/test-topics/${id}`, { method: 'PATCH', body: patch })
}

/** Đề của bản nháp như người làm thấy (không có đáp án). */
export function previewTest(id: string): Promise<PaperView> {
  return api<PaperView>(`/tests/${id}/preview`, { method: 'POST' })
}

/** Chấm thử phần trắc nghiệm, không lưu gì. */
export function scorePreview(id: string, answers: AnswerInput[]): Promise<PreviewScoreResult> {
  return api<PreviewScoreResult>(`/tests/${id}/preview/score`, {
    method: 'POST',
    body: { answers },
  })
}

async function postMultipart(path: string, form: FormData): Promise<Response> {
  const send = () => {
    const token = getAccessToken()
    return fetch(`${API_BASE_URL}${path}`, {
      method: 'POST',
      headers: token ? { Authorization: `Bearer ${token}` } : {},
      body: form,
      credentials: 'include',
    })
  }
  let response = await send()
  if (response.status === 401 && (await refreshSession())) {
    response = await send()
  }
  return response
}

/** Tải tệp âm thanh (mp3/m4a/wav/webm ≤ 20 MB); 422 FILE_TYPE_NOT_ALLOWED, 413 FILE_TOO_LARGE. */
export async function uploadTestMedia(file: File): Promise<AudioUpload> {
  const form = new FormData()
  form.append('file', file)
  const response = await postMultipart('/test-media', form)
  if (!response.ok) throw await ApiError.from(response)
  return (await response.json()) as AudioUpload
}

/** URL stream âm thanh (backend kiểm quyền, hỗ trợ Range). Không gắn thẳng vào `<audio>`: xem `fetchTestMedia`. */
export function testMediaUrl(assetId: string): string {
  return `${API_BASE_URL}/test-media/${encodeURIComponent(assetId)}`
}

/**
 * Tải âm thanh kèm header Authorization rồi trả blob để tạo object URL cho `<audio>` (R-19);
 * 401 thì refresh rồi thử lại một lần. Người gọi phải `URL.revokeObjectURL` khi rời trang.
 */
export async function fetchTestMedia(assetId: string, signal?: AbortSignal): Promise<Blob> {
  const send = () => {
    const token = getAccessToken()
    return fetch(testMediaUrl(assetId), {
      headers: token ? { Authorization: `Bearer ${token}` } : {},
      credentials: 'include',
      signal,
    })
  }
  let response = await send()
  if (response.status === 401 && (await refreshSession())) {
    response = await send()
  }
  if (!response.ok) throw await ApiError.from(response)
  return response.blob()
}

export function getPlacementSetting(): Promise<PlacementSetting> {
  return api<PlacementSetting>('/placement/setting')
}

/** `testId: null` bỏ chọn bài test đầu vào công khai. */
export function updatePlacementSetting(testId: string | null): Promise<PlacementSetting> {
  return api<PlacementSetting>('/placement/setting', { method: 'PUT', body: { testId } })
}

/** Gán hoặc bỏ gán (`testId: null`) bài test đầu vào riêng theo nhóm mục tiêu (Aim). */
export function updatePlacementAimSetting(
  goalType: PlacementGoalType,
  testId: string | null,
): Promise<PlacementSetting> {
  return api<PlacementSetting>(`/placement/setting/aims/${goalType}`, {
    method: 'PUT',
    body: { testId },
  })
}

/** Giáo vụ cho học viên làm lại test đầu vào sớm (dùng một lần). */
export function grantPlacementRetake(studentId: string): Promise<void> {
  return api<void>(`/students/${studentId}/placement-retake`, { method: 'POST' })
}

// ---------------------------------------------------------------------------
// Làm bài
// ---------------------------------------------------------------------------

export function getPlacement(params?: {
  goalType?: PlacementGoalType
  selfLevel?: SelfAssessedLevel
}): Promise<PlacementInfo> {
  return api<PlacementInfo>(
    withQuery('/placement', {
      goalType: params?.goalType,
      selfLevel: params?.selfLevel,
    }),
  )
}

/** Bắt đầu hoặc trả lượt đang mở; 409 RETAKE_NOT_YET (`details.nextAllowedAt`), 404 PLACEMENT_UNAVAILABLE. */
export function startPlacementAttempt(aim?: PlacementStartRequest): Promise<AttemptView> {
  return api<AttemptView>('/placement/attempts', {
    method: 'POST',
    body: aim,
  })
}

/** Lượt còn mở trả đề + câu đã lưu; đã nộp trả kết quả. */
export function getAttempt(id: string): Promise<AttemptView | AttemptResult> {
  return api<AttemptView | AttemptResult>(`/attempts/${id}`)
}

export function isAttemptOpen(attempt: AttemptView | AttemptResult): attempt is AttemptView {
  return attempt.status === 'IN_PROGRESS'
}

/** 409 ATTEMPT_CLOSED khi đã nộp hoặc quá hạn + 30 giây. */
export function saveAnswer(
  attemptId: string,
  questionId: string,
  answer: { selectedOptionIds?: string[]; textAnswer?: string },
): Promise<void> {
  return api<void>(`/attempts/${attemptId}/answers/${questionId}`, {
    method: 'PUT',
    body: answer,
  })
}

export function submitAttempt(id: string): Promise<AttemptResult> {
  return api<AttemptResult>(`/attempts/${id}/submit`, { method: 'POST' })
}

/** Tăng số lần nghe của nhóm; 409 PLAY_LIMIT_REACHED. */
export function recordPlay(attemptId: string, groupId: string): Promise<PlayResult> {
  return api<PlayResult>(`/attempts/${attemptId}/groups/${groupId}/play`, { method: 'POST' })
}

export function reportAudioIssue(attemptId: string): Promise<void> {
  return api<void>(`/attempts/${attemptId}/audio-issue`, { method: 'POST' })
}

/**
 * Thay cả danh sách từ đánh dấu của một câu (tối đa 50 từ, mỗi từ ≤ 64 ký tự). Dùng được khi lượt
 * đang mở và sau khi nộp (FR-S30); kết quả chỉ có mức của từ và mức từ vựng, không có đúng/sai.
 */
export function saveUnknownWords(
  attemptId: string,
  questionId: string,
  words: string[],
): Promise<UnknownWordsResult> {
  return api<UnknownWordsResult>(`/attempts/${attemptId}/questions/${questionId}/unknown-words`, {
    method: 'PUT',
    body: { words },
  })
}

export function listMyAttempts(source?: AttemptSource): Promise<MyAttempt[]> {
  return api<MyAttempt[]>(withQuery('/me/attempts', { source }))
}

export function listMyTestAssignments(): Promise<TestAssignment[]> {
  return api<TestAssignment[]>('/me/test-assignments')
}

// ---------------------------------------------------------------------------
// Chấm và giao bài
// ---------------------------------------------------------------------------

export function listGradingAttempts(params?: {
  status?: AttemptStatus
  source?: AttemptSource
}): Promise<GradingItem[]> {
  return api<GradingItem[]>(
    withQuery('/grading/attempts', {
      status: params?.status ?? 'AWAITING_GRADING',
      source: params?.source,
    }),
  )
}

/** Lượt làm nhìn từ người chấm (giáo vụ, người được giao chấm hoặc giáo viên phụ trách). */
export function getAttemptForGrading(id: string): Promise<GradingView> {
  return api<GradingView>(`/attempts/${id}`)
}

/** Giáo vụ giao giáo viên chấm lượt làm test đầu vào. */
export function assignGrader(attemptId: string, teacherId: string): Promise<void> {
  return api<void>(`/attempts/${attemptId}/grader`, { method: 'PUT', body: { teacherId } })
}

/** 0 ≤ points ≤ điểm của câu, ngoài khoảng → 422 POINTS_OUT_OF_RANGE. */
export function gradeAnswer(
  attemptId: string,
  questionId: string,
  data: { points: number; comment?: string },
): Promise<void> {
  return api<void>(`/attempts/${attemptId}/answers/${questionId}/grade`, {
    method: 'PUT',
    body: data,
  })
}

/** 422 REVEAL_NOT_ALLOWED khi cho xem đáp án với bài không phải Dạy học. */
export function createTestAssignment(data: CreateTestAssignment): Promise<TestAssignment> {
  return api<TestAssignment>('/test-assignments', { method: 'POST', body: data })
}

export function listTestAssignments(studentId: string): Promise<TestAssignment[]> {
  return api<TestAssignment[]>(withQuery('/test-assignments', { studentId }))
}

export function cancelTestAssignment(id: string): Promise<void> {
  return api<void>(`/test-assignments/${id}`, { method: 'DELETE' })
}

export function startAssignmentAttempt(assignmentId: string): Promise<AttemptView> {
  return api<AttemptView>(`/test-assignments/${assignmentId}/attempts`, { method: 'POST' })
}

/** `GET /students/{id}/proficiency` kèm khối `preliminary` của 002. */
export type ProficiencyWithPreliminary = ProficiencyDto & {
  preliminary?: PreliminaryProficiency | null
}

export function getProficiency(studentId: string): Promise<ProficiencyWithPreliminary> {
  return api<ProficiencyWithPreliminary>(`/students/${studentId}/proficiency`)
}

/** `GET /students/{id}/progress` kèm `testResults` của 002. */
export type ProgressWithTests = ProgressDto & { testResults?: ProgressTestResult[] }

export function getProgress(studentId: string): Promise<ProgressWithTests> {
  return api<ProgressWithTests>(`/students/${studentId}/progress`)
}
