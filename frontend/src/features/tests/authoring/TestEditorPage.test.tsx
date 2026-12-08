import { afterAll, afterEach, beforeAll, describe, expect, it, vi } from 'vitest'
import { act, cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createMemoryRouter, RouterProvider } from 'react-router'
import type { TestDetail, TestDraft, TestTopic } from '@/lib/api/types'
import TestEditorPage from './TestEditorPage'

vi.mock('@/app/AuthProvider', () => ({
  useAuth: () => ({ me: { id: 'adm', role: 'ADMIN', timezone: 'Asia/Ho_Chi_Minh' } }),
}))

const DETAIL: TestDetail = {
  id: 't1',
  title: 'Bài thử',
  purpose: 'PLACEMENT',
  scope: 'LIBRARY',
  status: 'DRAFT',
  ownerId: 'adm',
  currentVersionNumber: null,
  hasDraft: true,
  updatedAt: '2026-11-19T00:00:00Z',
  versions: [{ id: 'v1', number: 1, publishedAt: null }],
}

const DRAFT: TestDraft = {
  description: null,
  durationMinutes: null,
  cefrBands: [20, 40, 60, 75, 90],
  shuffleOptions: false,
  groups: [
    {
      id: 'g1',
      kind: 'SINGLE',
      passage: null,
      audioAssetId: null,
      maxPlays: null,
      questions: [
        {
          id: 'q1',
          type: 'SINGLE_CHOICE',
          prompt: 'Câu gốc',
          skill: 'GRAMMAR_VOCAB',
          points: 1,
          explanation: null,
          rubric: null,
          wordLimit: null,
          options: [
            { id: 'o1', text: 'A', correct: false },
            { id: 'o2', text: 'B', correct: false },
          ],
        },
      ],
    },
  ],
}

const TOPICS: TestTopic[] = [
  { id: 'tp-gioi-tu', name: 'Giới từ', active: true },
  { id: 'tp-qkd', name: 'Quá khứ đơn', active: true },
  { id: 'tp-cu', name: 'Chủ đề cũ', active: false },
]

// Handler PUT mặc định: lần lưu khi rời trang (unmount) luôn có handler khớp (review U4 F6)
const server = setupServer(
  http.get('*/api/v1/tests/t1', () => HttpResponse.json(DETAIL)),
  http.get('*/api/v1/tests/t1/draft', () => HttpResponse.json(DRAFT)),
  http.put('*/api/v1/tests/t1/draft', () =>
    HttpResponse.json({ savedAt: '2026-11-19T00:00:02Z', issues: [] }),
  ),
  http.get('*/api/v1/test-topics', () => HttpResponse.json(TOPICS)),
)

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' })
  // jsdom chưa có showModal/close của <dialog> (ConfirmDialog)
  HTMLDialogElement.prototype.showModal = function () {
    this.setAttribute('open', '')
  }
  HTMLDialogElement.prototype.close = function () {
    this.removeAttribute('open')
  }
})
afterEach(async () => {
  vi.useRealTimers()
  // Gỡ trang trước khi bỏ handler riêng của test (lần lưu lúc unmount phải có handler khớp),
  // rồi chờ request đó xong để không lọt sang test sau (review U4 F6)
  cleanup()
  await new Promise((resolve) => setTimeout(resolve, 50))
  server.resetHandlers()
})
afterAll(() => server.close())

function renderPage() {
  makeRouter()
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

let router: ReturnType<typeof createMemoryRouter>
function makeRouter() {
  router = createMemoryRouter(
    [
      { path: '/admin/tests/:id/edit', element: <TestEditorPage /> },
      { path: '/admin/tests/:id/preview', element: <h1>Trang xem trước</h1> },
      { path: '/admin/tests', element: <h1>Trang thư viện</h1> },
    ],
    { initialEntries: ['/admin/tests/t1/edit'] },
  )
}

describe('TestEditorPage (S-US2.7, S-US2.9, NFR-UX-01)', () => {
  it('sửa thì sau 1,5 s gọi PUT /draft đúng một lần, chỉ báo "Đang lưu" rồi "Đã lưu"', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    let release!: () => void
    const saves: TestDraft[] = []
    server.use(
      http.put('*/api/v1/tests/t1/draft', async ({ request }) => {
        saves.push((await request.json()) as TestDraft)
        await new Promise<void>((resolve) => (release = resolve))
        return HttpResponse.json({ savedAt: '2026-11-19T00:00:02Z', issues: [] })
      }),
    )
    const user = userEvent.setup({ delay: null, advanceTimers: vi.advanceTimersByTime })
    renderPage()

    const prompt = await screen.findByRole('textbox', { name: 'Nội dung câu 1' })
    await user.type(prompt, ' sửa')
    expect(screen.getByRole('status', { name: 'Trạng thái lưu' })).toHaveTextContent('Chưa lưu')

    await act(() => vi.advanceTimersByTimeAsync(1400))
    expect(saves).toHaveLength(0)
    await act(() => vi.advanceTimersByTimeAsync(200))
    await waitFor(() => expect(saves).toHaveLength(1))
    expect(screen.getByRole('status', { name: 'Trạng thái lưu' })).toHaveTextContent('Đang lưu')
    expect(saves[0].groups[0].questions[0].prompt).toBe('Câu gốc sửa')
    expect(JSON.stringify(saves[0])).not.toMatch(/"key"/)

    act(() => release())
    await waitFor(() =>
      expect(screen.getByRole('status', { name: 'Trạng thái lưu' })).toHaveTextContent('Đã lưu'),
    )
    await act(() => vi.advanceTimersByTimeAsync(5000))
    expect(saves).toHaveLength(1)
  }, 10_000)

  it('Xuất bản trả 422 thì hiện danh sách issues; bấm một lỗi đưa focus tới ô theo path', async () => {
    server.use(
      http.post('*/api/v1/tests/t1/publish', () =>
        HttpResponse.json(
          {
            status: 422,
            code: 'TEST_INVALID',
            detail: 'Bài kiểm tra còn lỗi',
            issues: [
              {
                path: 'groups[0].questions[0].options',
                code: 'NO_CORRECT_OPTION',
                message: 'Chưa đánh dấu đáp án đúng.',
              },
              {
                path: 'durationMinutes',
                code: 'DURATION_REQUIRED',
                message: 'Bài test đầu vào cần thời gian làm bài.',
              },
            ],
          },
          { status: 422 },
        ),
      ),
    )
    const user = userEvent.setup()
    renderPage()
    await screen.findByRole('textbox', { name: 'Nội dung câu 1' })

    await user.click(screen.getByRole('button', { name: 'Xuất bản' }))
    const panel = await screen.findByRole('region', { name: /Chưa xuất bản được: còn 2 lỗi/ })

    await user.click(
      within(panel).getByRole('button', { name: /Câu 1: Chưa đánh dấu đáp án đúng/ }),
    )
    expect(
      (document.activeElement as HTMLElement).closest(
        '[data-path="groups[0].questions[0].options"]',
      ),
    ).not.toBeNull()

    await user.click(within(panel).getByRole('button', { name: /Thông tin bài: Bài test đầu vào/ }))
    expect(document.activeElement).toBe(screen.getByLabelText('Thời gian làm bài (phút)'))
    expect(screen.getByLabelText('Thời gian làm bài (phút)')).toHaveAttribute(
      'aria-invalid',
      'true',
    )
  })

  it('thanh tổng điểm theo kỹ năng luôn hiện và cập nhật khi thêm câu', async () => {
    const user = userEvent.setup()
    server.use(
      http.put('*/api/v1/tests/t1/draft', () =>
        HttpResponse.json({ savedAt: '2026-11-19T00:00:02Z', issues: [] }),
      ),
    )
    renderPage()
    const bar = await screen.findByRole('region', { name: 'Tổng điểm theo kỹ năng' })
    expect(bar).toHaveTextContent('Ngữ pháp và từ vựng: 1')
    expect(bar).toHaveTextContent('1 câu')

    await user.click(screen.getByRole('button', { name: 'Tự luận' }))
    expect(bar).toHaveTextContent('Viết: 1')
    expect(bar).toHaveTextContent('2 câu')
    expect(screen.getByRole('textbox', { name: 'Nội dung câu 2' })).toHaveFocus()
  })

  const failSaves = () =>
    server.use(
      http.put('*/api/v1/tests/t1/draft', () =>
        HttpResponse.json({ status: 500, code: 'INTERNAL_ERROR' }, { status: 500 }),
      ),
    )

  it('Xem trước khi lưu nháp lỗi thì ở lại trình soạn (F2)', async () => {
    failSaves()
    const user = userEvent.setup()
    renderPage()
    await user.type(await screen.findByRole('textbox', { name: 'Nội dung câu 1' }), ' x')
    await user.click(screen.getByRole('button', { name: 'Xem trước' }))
    await waitFor(() =>
      expect(screen.getByRole('status', { name: 'Trạng thái lưu' })).toHaveTextContent(
        'Chưa lưu được',
      ),
    )
    expect(router.state.location.pathname).toBe('/admin/tests/t1/edit')
    expect(screen.queryByText('Trang xem trước')).not.toBeInTheDocument()
  })

  it('Xem trước khi lưu được thì lưu xong mới chuyển trang (F2)', async () => {
    const saves: unknown[] = []
    server.use(
      http.put('*/api/v1/tests/t1/draft', async ({ request }) => {
        saves.push(await request.json())
        return HttpResponse.json({ savedAt: '2026-11-19T00:00:02Z', issues: [] })
      }),
    )
    const user = userEvent.setup()
    renderPage()
    await user.type(await screen.findByRole('textbox', { name: 'Nội dung câu 1' }), ' x')
    await user.click(screen.getByRole('button', { name: 'Xem trước' }))
    expect(await screen.findByText('Trang xem trước')).toBeInTheDocument()
    expect(saves).toHaveLength(1)
  })

  it('rời trang khi còn thay đổi chưa lưu được thì hỏi lại; Ở lại giữ trang, Rời trang thì đi (F3)', async () => {
    failSaves()
    const user = userEvent.setup()
    renderPage()
    await user.type(await screen.findByRole('textbox', { name: 'Nội dung câu 1' }), ' x')

    await user.click(screen.getByRole('link', { name: 'Thư viện bài kiểm tra' }))
    const dialog = (await screen.findByText('Còn thay đổi chưa lưu')).closest('dialog')!
    expect(router.state.location.pathname).toBe('/admin/tests/t1/edit')

    await user.click(within(dialog).getByRole('button', { name: 'Ở lại' }))
    expect(router.state.location.pathname).toBe('/admin/tests/t1/edit')
    expect(screen.getByRole('textbox', { name: 'Nội dung câu 1' })).toHaveValue('Câu gốc x')

    await user.click(screen.getByRole('link', { name: 'Thư viện bài kiểm tra' }))
    const again = (await screen.findByText('Còn thay đổi chưa lưu')).closest('dialog')!
    await user.click(within(again).getByRole('button', { name: 'Rời trang' }))
    expect(await screen.findByText('Trang thư viện')).toBeInTheDocument()
  })

  it('gán mức, loại kiến thức, chủ đề cho câu thì tự lưu kèm nhãn; thanh tổng đếm theo mức và chủ đề (S-US2.15)', async () => {
    const saves: TestDraft[] = []
    server.use(
      http.put('*/api/v1/tests/t1/draft', async ({ request }) => {
        saves.push((await request.json()) as TestDraft)
        return HttpResponse.json({ savedAt: '2026-11-19T00:00:02Z', issues: [] })
      }),
    )
    const user = userEvent.setup()
    renderPage()
    const card = await screen.findByRole('article', { name: 'Câu 1' })
    const bar = screen.getByRole('region', { name: 'Số câu theo mức và chủ đề' })
    expect(bar).toHaveTextContent('chưa có câu nào gán mức')
    expect(bar).toHaveTextContent('Chưa gán mức: 1')

    await user.selectOptions(within(card).getByLabelText('Mức CEFR'), 'B1')
    await user.selectOptions(within(card).getByLabelText('Loại kiến thức'), 'Ngữ pháp')
    const topicSelect = within(card).getByLabelText('Chủ đề')
    // chủ đề ngừng dùng không có trong ô chọn
    expect(within(topicSelect).queryByRole('option', { name: 'Chủ đề cũ' })).toBeNull()
    await user.selectOptions(topicSelect, 'Giới từ')
    await user.selectOptions(within(card).getByLabelText('Chủ đề'), 'Quá khứ đơn')

    const chosen = within(card).getByRole('list', { name: 'Chủ đề của câu 1' })
    expect(
      within(chosen)
        .getAllByRole('listitem')
        .map((li) => li.textContent),
    ).toEqual(['Giới từBỏ', 'Quá khứ đơnBỏ'])
    expect(bar).toHaveTextContent('B1: 1')
    expect(bar).toHaveTextContent('Giới từ: 1')
    expect(bar).toHaveTextContent('Quá khứ đơn: 1')

    await user.click(
      within(chosen).getByRole('button', { name: 'Bỏ chủ đề Quá khứ đơn khỏi câu 1' }),
    )
    expect(bar).not.toHaveTextContent('Quá khứ đơn')

    await waitFor(
      () => {
        const q = saves.at(-1)?.groups[0].questions[0]
        expect([q?.level, q?.knowledge, q?.topicIds]).toEqual(['B1', 'GRAMMAR', ['tp-gioi-tu']])
      },
      { timeout: 4000 },
    )
  }, 10_000)

  it('câu đang gắn chủ đề đã ngừng dùng vẫn hiện tên kèm "(ngừng dùng)"', async () => {
    server.use(
      http.get('*/api/v1/tests/t1/draft', () =>
        HttpResponse.json({
          ...DRAFT,
          groups: [
            {
              ...DRAFT.groups[0],
              questions: [{ ...DRAFT.groups[0].questions[0], level: 'A2', topicIds: ['tp-cu'] }],
            },
          ],
        }),
      ),
    )
    renderPage()
    const card = await screen.findByRole('article', { name: 'Câu 1' })
    expect(
      await within(card).findByText('Chủ đề cũ (ngừng dùng)', undefined, { timeout: 2000 }),
    ).toBeInTheDocument()
    expect(within(card).getByLabelText('Mức CEFR')).toHaveValue('A2')
  })

  it('xuất bản bị chặn vì thiếu nhãn: lỗi mới hiện tiếng Việt và nhảy tới ô nhãn', async () => {
    server.use(
      http.post('*/api/v1/tests/t1/publish', () =>
        HttpResponse.json(
          {
            status: 422,
            code: 'TEST_INVALID',
            detail: 'Bài kiểm tra còn lỗi',
            issues: [
              {
                path: 'groups[0].questions[0].level',
                code: 'QUESTION_LEVEL_MISSING',
                message: 'Câu hỏi chưa gán mức CEFR',
              },
              {
                path: 'groups[0].questions[0].topicIds',
                code: 'QUESTION_TOPIC_MISSING',
                message: 'Câu hỏi chưa gắn chủ đề nào',
              },
            ],
          },
          { status: 422 },
        ),
      ),
    )
    const user = userEvent.setup()
    renderPage()
    const card = await screen.findByRole('article', { name: 'Câu 1' })
    await user.click(screen.getByRole('button', { name: 'Xuất bản' }))
    const panel = await screen.findByRole('region', { name: /Chưa xuất bản được: còn 2 lỗi/ })
    await user.click(within(panel).getByRole('button', { name: /Câu 1: Câu hỏi chưa gắn chủ đề/ }))
    expect(document.activeElement).toBe(within(card).getByLabelText('Chủ đề'))
    expect(within(card).getByLabelText('Mức CEFR')).toHaveAttribute('aria-invalid', 'true')
    expect(within(card).getAllByText('Câu hỏi chưa gán mức CEFR').length).toBeGreaterThan(0)
  })

  it('rời trang khi đã lưu hết thì không hỏi (F3)', async () => {
    const user = userEvent.setup()
    renderPage()
    await screen.findByRole('textbox', { name: 'Nội dung câu 1' })
    await user.click(screen.getByRole('link', { name: 'Thư viện bài kiểm tra' }))
    expect(await screen.findByText('Trang thư viện')).toBeInTheDocument()
  })

  it('sửa tên bài: tự lưu gửi title mới; tên rỗng thì báo lỗi và không gửi (T246)', async () => {
    const saves: TestDraft[] = []
    server.use(
      http.put('*/api/v1/tests/t1/draft', async ({ request }) => {
        saves.push((await request.json()) as TestDraft)
        return HttpResponse.json({ savedAt: '2026-11-19T00:00:02Z', issues: [] })
      }),
    )
    const user = userEvent.setup()
    renderPage()
    const title = await screen.findByLabelText('Tên bài')
    expect(title).toHaveValue('Bài thử')

    await user.clear(title)
    expect(screen.getByText('Chưa nhập tên bài')).toBeInTheDocument()
    await user.type(title, 'Bài mới')
    await waitFor(() => expect(saves.at(-1)?.title).toBe('Bài mới'), { timeout: 4000 })
    expect(saves.every((d) => d.title && d.title.trim() !== '')).toBe(true)
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Bài mới')
  }, 10_000)

  it('bài Test đầu vào không hiện bảng ngưỡng CEFR; bài Dạy học thì có (T247)', async () => {
    renderPage()
    await screen.findByRole('textbox', { name: 'Nội dung câu 1' })
    expect(screen.queryByRole('group', { name: /Ngưỡng quy đổi CEFR/ })).not.toBeInTheDocument()
    expect(screen.getByText(/không dùng bảng ngưỡng quy đổi/)).toBeInTheDocument()
    cleanup()

    server.use(
      http.get('*/api/v1/tests/t1', () => HttpResponse.json({ ...DETAIL, purpose: 'TEACHING' })),
    )
    renderPage()
    expect(await screen.findByRole('group', { name: /Ngưỡng quy đổi CEFR/ })).toBeInTheDocument()
  })
})
