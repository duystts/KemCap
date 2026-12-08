import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { learningHandlers, resetPathDraftMock, seedPathDraftMock } from '@/mocks/handlers/learning'
import {
  fetchArchivedPaths,
  fetchLearningPath,
  fetchPathDraft,
  fetchPathRevisions,
  regeneratePathDraft,
} from '@/lib/api/learning'
import { MemoryRouter } from 'react-router'
import { catalogHandlers } from '@/mocks/handlers/catalog'
import StudentsListPage from '@/features/catalog/profiles/StudentsListPage'
import PathDraftPanel from './PathDraftPanel'
import { DRAFT_CHANGED_MESSAGE } from './draftState'

// 003 T039, T043: panel bản nháp chạy trên MSW learning.ts (S-US2.1–2.4, S-US3.1–3.2, S-X.1).
const auth = vi.hoisted(() => ({ role: 'TEACHER' }))
vi.mock('@/app/AuthProvider', () => ({
  useAuth: () => ({ me: { id: 'user-teacher-1', role: auth.role } }),
}))

const toastMock = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('sonner', () => ({ toast: toastMock }))

const server = setupServer(...learningHandlers, ...catalogHandlers)
const requested: string[] = []
server.events.on('request:start', ({ request }) => {
  requested.push(new URL(request.url).pathname)
})

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
beforeEach(() => {
  resetPathDraftMock()
  requested.length = 0
  toastMock.success.mockClear()
  toastMock.error.mockClear()
  auth.role = 'TEACHER'
})
afterEach(() => {
  cleanup()
  server.resetHandlers()
})
afterAll(() => server.close())

const STUDENT = 'user-student-1'

function renderPanel(studentId = STUDENT) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <PathDraftPanel studentId={studentId} />
    </QueryClientProvider>,
  )
}

async function findPanel() {
  return screen.findByRole('region', { name: /Bản nháp lộ trình:/ })
}

describe('PathDraftPanel — xem và sửa (US2)', () => {
  it('hiện nhãn nháp, tóm tắt chẩn đoán (giờ VN) và cây chặng sinh theo luật', async () => {
    renderPanel()
    const panel = await findPanel()
    expect(within(panel).getByText('Bản nháp — học viên chưa thấy')).toBeInTheDocument()

    const summary = within(panel).getByRole('region', { name: 'Tóm tắt chẩn đoán test đầu vào' })
    expect(summary).toHaveTextContent('Ngày làm test: 28/11/2026')
    expect(summary).toHaveTextContent(/Mức tổng:\s*A2/)
    const skills = within(summary).getByRole('list', { name: 'Mức theo kỹ năng' })
    expect(within(skills).getByText('Nghe').parentElement).toHaveTextContent('A1')
    expect(within(skills).getByText('Nói').parentElement).toHaveTextContent('Chưa đánh giá')
    const weak = within(summary).getByRole('list', { name: 'Chủ đề yếu' })
    expect(within(weak).getByText('Hiện tại hoàn thành — sai 3/4')).toBeInTheDocument()
    expect(summary).toHaveTextContent(/Mức từ vựng ước lượng\s*A2/)
    expect(summary).toHaveTextContent('Ngữ pháp — đúng 3/8 điểm')

    expect(within(panel).getByLabelText('Tên chặng 3')).toHaveValue('Nâng kỹ năng lên B1')
    expect(within(panel).getByLabelText('Tên chủ đề 3.2')).toHaveValue('Đọc: A2 → B1')
    expect(within(panel).getByLabelText('Mục tiêu chủ đề 1.1')).toHaveValue(
      'Sai 3/4 câu ở test đầu vào; ôn và luyện đến khi làm đúng ổn định',
    )
  })

  it('lưu nháp không hỏi lý do, không ghi lịch sử; chưa lưu thì chưa duyệt được', async () => {
    renderPanel()
    const panel = await findPanel()
    const title = within(panel).getByLabelText('Tên chủ đề 1.1')
    await userEvent.clear(title)
    await userEvent.type(title, 'Thì hiện tại hoàn thành')

    expect(within(panel).getByRole('button', { name: 'Duyệt' })).toBeDisabled()
    expect(panel).toHaveTextContent('Lưu thay đổi trước khi duyệt.')

    await userEvent.click(within(panel).getByRole('button', { name: 'Lưu bản nháp' }))
    expect(screen.queryByLabelText(/Lý do điều chỉnh/)).not.toBeInTheDocument()

    await waitFor(() =>
      expect(within(panel).getByRole('button', { name: 'Duyệt' })).not.toBeDisabled(),
    )
    const state = await fetchPathDraft(STUDENT)
    expect(state.draft?.version).toBe(1)
    expect(state.draft?.milestones[0]?.topics[0]?.title).toBe('Thì hiện tại hoàn thành')
    // nháp không có lịch sử điều chỉnh (REL-05)
    await expect(fetchPathRevisions(state.draft!.id)).rejects.toMatchObject({ status: 404 })
  })

  it('duyệt khi đã có lộ trình: bắt nhập lý do, lộ trình cũ được lưu trữ', async () => {
    renderPanel()
    const panel = await findPanel()
    const draftId = (await fetchPathDraft(STUDENT)).draft!.id

    await userEvent.click(within(panel).getByRole('button', { name: 'Duyệt' }))
    const dialog = screen.getByRole('dialog', { name: 'Duyệt và thay lộ trình đang dùng' })
    const confirm = within(dialog).getByRole('button', { name: 'Duyệt' })
    expect(confirm).toBeDisabled()
    await userEvent.type(within(dialog).getByLabelText('Lý do thay lộ trình'), 'Theo test mới')
    await userEvent.click(confirm)

    // hết nháp; lộ trình đang dùng lập từ chính kết quả mới nhất → không mời sinh lại (review-U4 F3)
    await waitFor(() =>
      expect(screen.queryByRole('region', { name: /Bản nháp lộ trình:/ })).not.toBeInTheDocument(),
    )
    await new Promise((r) => setTimeout(r, 50))
    expect(
      screen.queryByRole('button', { name: 'Sinh bản nháp từ test đầu vào' }),
    ).not.toBeInTheDocument()
    const active = await fetchLearningPath(STUDENT)
    expect(active?.id).toBe(draftId)
    expect(active?.source).toBe('PLACEMENT')
    expect(await fetchArchivedPaths(STUDENT)).toHaveLength(1)
    expect((await fetchPathRevisions(draftId))[0]?.reason).toBe('Theo test mới')
  })

  it('duyệt khi chưa có lộ trình: một nút, không hỏi lý do', async () => {
    seedPathDraftMock('stu-new', { placement: true, draft: true })
    renderPanel('stu-new')
    const panel = await findPanel()

    await userEvent.click(within(panel).getByRole('button', { name: 'Duyệt' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    await waitFor(async () => expect((await fetchLearningPath('stu-new'))?.status).toBe('ACTIVE'))
    const revisions = await fetchPathRevisions((await fetchLearningPath('stu-new'))!.id)
    expect(revisions[0]?.reason).toBe('Duyệt lộ trình lập từ test đầu vào ngày 28/11/2026')
    expect(await fetchArchivedPaths('stu-new')).toEqual([])
  })

  it('409 khi lưu → thông điệp tải lại; bấm Tải lại thì nạp bản mới', async () => {
    server.use(
      http.put('*/api/v1/path-drafts/:pathId', () =>
        HttpResponse.json(
          { status: 409, code: 'CONCURRENT_MODIFICATION', detail: 'Dữ liệu vừa thay đổi' },
          { status: 409 },
        ),
      ),
    )
    renderPanel()
    const panel = await findPanel()
    await userEvent.type(within(panel).getByLabelText('Tên chủ đề 1.1'), ' x')
    await userEvent.click(within(panel).getByRole('button', { name: 'Lưu bản nháp' }))

    expect(await within(panel).findByRole('alert')).toHaveTextContent(DRAFT_CHANGED_MESSAGE)
    expect(within(panel).getByRole('button', { name: 'Duyệt' })).toBeDisabled()

    await userEvent.click(within(panel).getByRole('button', { name: 'Tải lại' }))
    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
    expect(within(await findPanel()).getByLabelText('Tên chủ đề 1.1')).toHaveValue(
      'Hiện tại hoàn thành',
    )
  })

  it('404 (nháp vừa bị thay) → cùng thông điệp tải lại', async () => {
    renderPanel()
    const panel = await findPanel()
    // người khác sinh lại trong lúc đang mở → nháp đang xem không còn
    await regeneratePathDraft(STUDENT, true)

    await userEvent.click(within(panel).getByRole('button', { name: 'Bỏ' }))
    await userEvent.click(screen.getByRole('button', { name: 'Bỏ bản nháp' }))

    expect(await within(panel).findByRole('alert')).toHaveTextContent(DRAFT_CHANGED_MESSAGE)
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect((await fetchPathDraft(STUDENT)).draft).not.toBeNull()
  })
})

describe('PathDraftPanel — phân quyền (S-X.1)', () => {
  it('học viên: không render gì và không gọi API bản nháp', async () => {
    auth.role = 'STUDENT'
    const { container } = renderPanel()
    await new Promise((r) => setTimeout(r, 50))
    expect(container).toBeEmptyDOMElement()
    expect(requested.some((p) => p.includes('path-draft'))).toBe(false)
  })

  it('giáo viên không phụ trách (API 404): không render gì', async () => {
    server.use(
      http.get('*/api/v1/students/:id/path-draft', () =>
        HttpResponse.json({ status: 404, code: 'NOT_FOUND', detail: 'x' }, { status: 404 }),
      ),
    )
    const { container } = renderPanel()
    await waitFor(() => expect(requested.some((p) => p.includes('path-draft'))).toBe(true))
    await new Promise((r) => setTimeout(r, 50))
    expect(container).toBeEmptyDOMElement()
  })
})

describe('PathDraftPanel — bỏ và sinh lại (US3)', () => {
  it('Bỏ hỏi xác nhận; hủy thì giữ, xác nhận thì xóa và hiện nút sinh từ test đầu vào', async () => {
    renderPanel()
    const panel = await findPanel()

    await userEvent.click(within(panel).getByRole('button', { name: 'Bỏ' }))
    expect(screen.getByRole('dialog', { name: 'Bỏ bản nháp lộ trình?' })).toHaveTextContent(
      'Lộ trình đang dùng của học viên (nếu có) không đổi.',
    )
    await userEvent.click(screen.getByRole('button', { name: 'Hủy' }))
    expect((await fetchPathDraft(STUDENT)).draft).not.toBeNull()

    await userEvent.click(within(panel).getByRole('button', { name: 'Bỏ' }))
    await userEvent.click(screen.getByRole('button', { name: 'Bỏ bản nháp' }))
    const generate = await screen.findByRole('button', { name: 'Sinh bản nháp từ test đầu vào' })
    expect((await fetchPathDraft(STUDENT)).draft).toBeNull()
    expect((await fetchLearningPath(STUDENT))?.id).toBe('lp-1')

    await userEvent.click(generate)
    expect(await findPanel()).toBeInTheDocument()
    expect((await fetchPathDraft(STUDENT)).draft?.generatedBy).toBe('user-teacher-1')
  })

  it('Sinh lại khi đang có nháp: cảnh báo mất chỉnh sửa, xác nhận thì thay', async () => {
    renderPanel()
    const panel = await findPanel()
    const before = (await fetchPathDraft(STUDENT)).draft!.id

    await userEvent.click(within(panel).getByRole('button', { name: 'Sinh lại' }))
    const dialog = screen.getByRole('dialog', { name: 'Sinh lại bản nháp?' })
    expect(dialog).toHaveTextContent('Mọi chỉnh sửa trên bản nháp hiện tại sẽ mất.')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Sinh lại' }))

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    const after = (await fetchPathDraft(STUDENT)).draft!
    expect(after.id).not.toBe(before)
    expect(await findPanel()).toHaveTextContent('Sinh lại thủ công')
  })

  it('chưa có kết quả test đầu vào: Sinh lại bị vô hiệu kèm giải thích', async () => {
    seedPathDraftMock('stu-old', { placement: false, draft: true })
    renderPanel('stu-old')
    const panel = await findPanel()
    expect(within(panel).getByRole('button', { name: 'Sinh lại' })).toBeDisabled()
    expect(panel).toHaveTextContent(
      'Chưa sinh lại được: học viên chưa có kết quả test đầu vào đã chấm xong.',
    )
  })

  it('không nháp, không kết quả test đầu vào: không hiện gì', async () => {
    const { container } = renderPanel('user-student-2')
    await waitFor(() => expect(requested.some((p) => p.includes('path-draft'))).toBe(true))
    await new Promise((r) => setTimeout(r, 50))
    expect(container).toBeEmptyDOMElement()
  })
})

describe('PathDraftPanel — bàn phím và ca biên (review-U4 F2, F6)', () => {
  it('hộp duyệt: focus vào ô lý do, Esc đóng và trả focus về nút Duyệt', async () => {
    renderPanel()
    const panel = await findPanel()
    const approveButton = within(panel).getByRole('button', { name: 'Duyệt' })
    await userEvent.click(approveButton)
    const dialog = screen.getByRole('dialog', { name: 'Duyệt và thay lộ trình đang dùng' })
    expect(within(dialog).getByLabelText('Lý do thay lộ trình')).toHaveFocus()

    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(approveButton).toHaveFocus()
  })

  it('duyệt nhận 422 PATH_DRAFT_EMPTY → báo lỗi, nháp giữ nguyên', async () => {
    seedPathDraftMock('stu-new', { placement: true, draft: true })
    server.use(
      http.post('*/api/v1/path-drafts/:pathId/approve', () =>
        HttpResponse.json(
          {
            status: 422,
            code: 'PATH_DRAFT_EMPTY',
            detail: 'Bản nháp chưa có chặng nào, chưa thể duyệt',
          },
          { status: 422 },
        ),
      ),
    )
    renderPanel('stu-new')
    const panel = await findPanel()
    await userEvent.click(within(panel).getByRole('button', { name: 'Duyệt' }))

    await waitFor(() =>
      expect(toastMock.error).toHaveBeenCalledWith('Bản nháp chưa có chặng nào, chưa thể duyệt'),
    )
    expect(within(panel).queryByRole('alert')).not.toBeInTheDocument()
    expect((await fetchPathDraft('stu-new')).draft).not.toBeNull()
  })

  it('duyệt nhận 400 thiếu lý do → báo lỗi trường reason, hộp lý do vẫn mở', async () => {
    server.use(
      http.post('*/api/v1/path-drafts/:pathId/approve', () =>
        HttpResponse.json(
          {
            status: 400,
            code: 'VALIDATION_FAILED',
            detail: 'Dữ liệu không hợp lệ',
            errors: [{ field: 'reason', message: 'Cần ghi lý do thay lộ trình đang dùng' }],
          },
          { status: 400 },
        ),
      ),
    )
    renderPanel()
    const panel = await findPanel()
    await userEvent.click(within(panel).getByRole('button', { name: 'Duyệt' }))
    const dialog = screen.getByRole('dialog', { name: 'Duyệt và thay lộ trình đang dùng' })
    await userEvent.type(within(dialog).getByLabelText('Lý do thay lộ trình'), '   x')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Duyệt' }))

    await waitFor(() =>
      expect(toastMock.error).toHaveBeenCalledWith(
        'Cần ghi lý do thay lộ trình đang dùng (reason)',
      ),
    )
    expect(screen.getByRole('dialog')).toBeInTheDocument()
  })

  it('"Sinh bản nháp" nhận 409 PATH_DRAFT_EXISTS → thông điệp tải lại, Tải lại thì thấy nháp', async () => {
    seedPathDraftMock('stu-new', { placement: true, draft: false })
    renderPanel('stu-new')
    const generate = await screen.findByRole('button', { name: 'Sinh bản nháp từ test đầu vào' })
    // hệ thống vừa sinh nháp trong lúc đang mở
    await regeneratePathDraft('stu-new', false)
    await userEvent.click(generate)

    expect(await screen.findByRole('alert')).toHaveTextContent(DRAFT_CHANGED_MESSAGE)
    await userEvent.click(screen.getByRole('button', { name: 'Tải lại' }))
    expect(await findPanel()).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('nhãn "Có lộ trình chờ duyệt" ở danh sách học viên mất sau khi duyệt', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <StudentsListPage />
          <PathDraftPanel studentId={STUDENT} />
        </MemoryRouter>
      </QueryClientProvider>,
    )
    expect(await screen.findByRole('link', { name: 'Có lộ trình chờ duyệt' })).toBeInTheDocument()

    const panel = await findPanel()
    await userEvent.click(within(panel).getByRole('button', { name: 'Duyệt' }))
    const dialog = screen.getByRole('dialog', { name: 'Duyệt và thay lộ trình đang dùng' })
    await userEvent.type(within(dialog).getByLabelText('Lý do thay lộ trình'), 'Theo test mới')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Duyệt' }))

    await waitFor(() =>
      expect(screen.queryByRole('link', { name: 'Có lộ trình chờ duyệt' })).not.toBeInTheDocument(),
    )
  })
})
