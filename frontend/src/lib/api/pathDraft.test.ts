import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest'
import { setupServer } from 'msw/node'
import { learningHandlers, resetPathDraftMock } from '@/mocks/handlers/learning'
import { ApiError } from './client'
import {
  approvePathDraft,
  discardPathDraft,
  fetchArchivedPaths,
  fetchLearningPath,
  fetchPathDraft,
  fetchPathDrafts,
  regeneratePathDraft,
  updatePathDraft,
} from './learning'

// API bản nháp lộ trình (003 T015) chạy trên MSW learning.ts (T016): đủ nhánh 404/409/422.
const server = setupServer(...learningHandlers)

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
beforeEach(() => resetPathDraftMock())
afterEach(() => server.resetHandlers())
afterAll(() => server.close())

const STUDENT = 'user-student-1'

async function errorOf(promise: Promise<unknown>): Promise<ApiError> {
  try {
    await promise
  } catch (e) {
    if (e instanceof ApiError) return e
    throw e
  }
  throw new Error('Không có lỗi')
}

describe('API bản nháp lộ trình (003)', () => {
  it('đọc trạng thái nháp: nháp 3 chặng kèm chẩn đoán, có lộ trình đang dùng', async () => {
    const state = await fetchPathDraft(STUDENT)
    expect(state.hasActivePath).toBe(true)
    expect(state.latestPlacement?.attemptId).toBe('att-placement-1')
    expect(state.draft?.milestones).toHaveLength(3)
    expect(state.draft?.generatedBy).toBeNull()
    expect(state.draft?.diagnosis.notAssessed).toEqual(['SPEAKING'])
    expect(await fetchPathDrafts()).toEqual([
      expect.objectContaining({ studentId: STUDENT, pathId: state.draft?.id }),
    ])
  })

  it('học viên chưa có kết quả test đầu vào: không có nháp, sinh lại → 422', async () => {
    const state = await fetchPathDraft('user-student-2')
    expect(state).toEqual({ draft: null, latestPlacement: null, hasActivePath: false })
    const error = await errorOf(regeneratePathDraft('user-student-2', false))
    expect(error.status).toBe(422)
    expect(error.code).toBe('NO_PLACEMENT_RESULT')
  })

  it('sinh lại khi đang có nháp cần xác nhận thay (409), replace=true thì thay', async () => {
    const before = (await fetchPathDraft(STUDENT)).draft!
    const error = await errorOf(regeneratePathDraft(STUDENT, false))
    expect(error.code).toBe('PATH_DRAFT_EXISTS')
    const replaced = await regeneratePathDraft(STUDENT, true)
    expect(replaced.id).not.toBe(before.id)
    // thao tác trên nháp cũ → 404 (FE coi như xung đột)
    expect(
      (await errorOf(updatePathDraft(before.id, { title: 'X', milestones: [] }, 0))).status,
    ).toBe(404)
  })

  it('sửa nháp tăng version; version cũ → 409 CONCURRENT_MODIFICATION', async () => {
    const draft = (await fetchPathDraft(STUDENT)).draft!
    const saved = await updatePathDraft(
      draft.id,
      { title: 'Lộ trình đã sửa', milestones: [{ title: 'Chặng 1', topics: [{ title: 'Mục' }] }] },
      draft.version,
    )
    expect(saved.version).toBe(draft.version + 1)
    expect(saved.milestones[0]?.topics[0]?.title).toBe('Mục')
    const error = await errorOf(
      updatePathDraft(draft.id, { title: 'Khác', milestones: [] }, draft.version),
    )
    expect(error.code).toBe('CONCURRENT_MODIFICATION')
  })

  it('duyệt: đã có lộ trình thì thiếu lý do → 400; có lý do → lộ trình mới, cũ lưu trữ', async () => {
    const draft = (await fetchPathDraft(STUDENT)).draft!
    const missing = await errorOf(approvePathDraft(draft.id, draft.version))
    expect(missing.status).toBe(400)
    expect(missing.errors[0]?.field).toBe('reason')

    const path = await approvePathDraft(draft.id, draft.version, 'Theo kết quả test mới')
    expect(path.status).toBe('ACTIVE')
    expect(path.source).toBe('PLACEMENT')
    expect((await fetchLearningPath(STUDENT))?.id).toBe(draft.id)
    const archived = await fetchArchivedPaths(STUDENT)
    expect(archived).toHaveLength(1)
    expect(archived[0]?.status).toBe('ARCHIVED')
    expect((await fetchPathDraft(STUDENT)).draft).toBeNull()
  })

  it('duyệt nháp không có chặng → 422 PATH_DRAFT_EMPTY', async () => {
    const draft = (await fetchPathDraft(STUDENT)).draft!
    const empty = await updatePathDraft(draft.id, { title: 'Rỗng', milestones: [] }, draft.version)
    const error = await errorOf(approvePathDraft(empty.id, empty.version, 'x'))
    expect(error.status).toBe(422)
    expect(error.code).toBe('PATH_DRAFT_EMPTY')
  })

  it('bỏ nháp: sai version → 409, đúng → 204 rồi không còn nháp', async () => {
    const draft = (await fetchPathDraft(STUDENT)).draft!
    expect((await errorOf(discardPathDraft(draft.id, draft.version + 1))).status).toBe(409)
    await expect(discardPathDraft(draft.id, draft.version)).resolves.toBeUndefined()
    expect((await fetchPathDraft(STUDENT)).draft).toBeNull()
    expect((await errorOf(discardPathDraft(draft.id, draft.version))).status).toBe(404)
  })
})
