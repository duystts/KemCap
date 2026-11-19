import { afterAll, afterEach, beforeAll, describe, expect, it, vi } from 'vitest'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes } from 'react-router'
import type { TestDetail, TestDraft } from '@/lib/api/types'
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

const server = setupServer(
  http.get('*/api/v1/tests/t1', () => HttpResponse.json(DETAIL)),
  http.get('*/api/v1/tests/t1/draft', () => HttpResponse.json(DRAFT)),
)

beforeAll(() => server.listen())
afterEach(() => {
  server.resetHandlers()
  vi.useRealTimers()
})
afterAll(() => server.close())

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/admin/tests/t1/edit']}>
        <Routes>
          <Route path="/admin/tests/:id/edit" element={<TestEditorPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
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
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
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
  })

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
})
