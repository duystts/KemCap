import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes } from 'react-router'
import { setAccessToken } from '@/lib/api/client'
import {
  getMockAttempt,
  MOCK_STUDENT_ID,
  resetTestsTakingMock,
  seedAttempt,
  testsTakingHandlers,
} from '@/mocks/handlers/tests-taking'
import { queueStorageKey } from './useAnswerQueue'
import AttemptPage from './AttemptPage'

// FR-S16, FR-S09(d), S-US3.2–S-US3.4, M-21; NFR-REL-02, REL-03.
const server = setupServer(...testsTakingHandlers)
const playSpy = vi.fn()

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' })
  HTMLDialogElement.prototype.showModal = function () {
    this.setAttribute('open', '')
  }
  HTMLDialogElement.prototype.close = function () {
    this.removeAttribute('open')
  }
})
beforeEach(() => {
  resetTestsTakingMock()
  sessionStorage.clear()
  setAccessToken(`mock-token-${MOCK_STUDENT_ID}`)
  URL.createObjectURL = vi.fn(() => 'blob:bai-nghe')
  URL.revokeObjectURL = vi.fn()
  playSpy.mockReset()
  HTMLMediaElement.prototype.play = function () {
    playSpy()
    return Promise.resolve()
  }
  HTMLMediaElement.prototype.pause = vi.fn()
  server.use(
    http.get('*/api/v1/test-media/:id', () =>
      HttpResponse.arrayBuffer(new Uint8Array([1, 2, 3]).buffer, {
        headers: { 'Content-Type': 'audio/mpeg' },
      }),
    ),
  )
})
afterEach(async () => {
  cleanup()
  await new Promise((resolve) => setTimeout(resolve, 30))
  server.resetHandlers()
})
afterAll(() => {
  setAccessToken(null)
  server.close()
})

function renderPage(id: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[`/student/attempts/${id}`]}>
        <Routes>
          <Route path="/student/attempts/:id" element={<AttemptPage />} />
          <Route path="/student/attempts/:id/result" element={<p>Trang kết quả</p>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

/** Nhóm lựa chọn của câu số n (tên nhóm bắt đầu bằng "Câu n."). */
const question = (n: number) =>
  screen.getByRole(n === 4 ? 'group' : 'radiogroup', { name: new RegExp(`^Câu ${n}[.]`) })

const networkDown = () =>
  server.use(http.put('*/api/v1/attempts/:id/answers/:questionId', () => HttpResponse.error()))

describe('AttemptPage', () => {
  it('hiện đồng hồ, lưới số câu, câu đã lưu khi tải lại; trả lời thì lưu và báo "Đã lưu"', async () => {
    const user = userEvent.setup()
    seedAttempt({
      id: 'att-a',
      answers: { q2: { selectedOptionIds: ['q2-o2'], textAnswer: null } },
    })
    renderPage('att-a')
    expect(await screen.findByRole('timer', { name: 'Thời gian còn lại' })).toHaveTextContent(
      /^(20:00|19:5\d)$/,
    )
    const grid = screen.getByRole('navigation', { name: 'Danh sách câu' })
    expect(within(grid).getAllByRole('link')).toHaveLength(10)
    expect(within(grid).getByRole('link', { name: 'Câu 2, đã trả lời' })).toBeInTheDocument()
    expect(within(question(2)).getByRole('radio', { name: 'on' })).toBeChecked()

    await user.click(within(question(1)).getByRole('radio', { name: 'at' }))
    expect(within(grid).getByRole('link', { name: 'Câu 1, đã trả lời' })).toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('Đã lưu'))
    expect(getMockAttempt('att-a')?.answers.q1).toEqual({
      selectedOptionIds: ['q1-o1'],
      textAnswer: null,
    })
  })

  it('nút phát đếm lượt nghe và khóa khi plays = maxPlays', async () => {
    const user = userEvent.setup()
    seedAttempt({ id: 'att-p', plays: { 'g-listen': 1 } })
    renderPage('att-p')
    const play = await screen.findByRole('button', { name: 'Nghe (còn 1 lần)' })
    await user.click(play)
    expect(playSpy).toHaveBeenCalledTimes(1)
    expect(await screen.findByRole('button', { name: 'Đã nghe hết số lần' })).toBeDisabled()
    expect(getMockAttempt('att-p')?.plays['g-listen']).toBe(2)
  })

  it('409 PLAY_LIMIT_REACHED thì khóa nút, không phát', async () => {
    const user = userEvent.setup()
    seedAttempt({ id: 'att-p2' })
    server.use(
      http.post('*/api/v1/attempts/:id/groups/:groupId/play', () =>
        HttpResponse.json({ status: 409, code: 'PLAY_LIMIT_REACHED' }, { status: 409 }),
      ),
    )
    renderPage('att-p2')
    await user.click(await screen.findByRole('button', { name: 'Nghe (còn 2 lần)' }))
    expect(await screen.findByRole('button', { name: 'Đã nghe hết số lần' })).toBeDisabled()
    expect(playSpy).not.toHaveBeenCalled()
  })

  it('Báo lỗi âm thanh gọi audio-issue, vẫn làm bài được', async () => {
    const user = userEvent.setup()
    seedAttempt({ id: 'att-i' })
    renderPage('att-i')
    await user.click(await screen.findByRole('button', { name: 'Báo lỗi âm thanh' }))
    expect(await screen.findByText(/Đã báo lỗi âm thanh/)).toBeInTheDocument()
    expect(getMockAttempt('att-i')?.audioIssueReported).toBe(true)
    expect(screen.getByRole('radio', { name: 'In a bank' })).toBeEnabled()
  })

  it('không nộp khi còn câu chưa lưu (mất mạng); có mạng lại thì nộp được', async () => {
    const user = userEvent.setup()
    seedAttempt({ id: 'att-s' })
    networkDown()
    renderPage('att-s')
    await screen.findByRole('timer')
    await user.click(within(question(1)).getByRole('radio', { name: 'at' }))
    await waitFor(() =>
      expect(screen.getByRole('status')).toHaveTextContent('Chưa lưu, đang thử lại'),
    )
    await user.click(screen.getByRole('button', { name: 'Nộp bài' }))
    await user.click(await screen.findByRole('button', { name: 'Xác nhận nộp' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(/chưa lưu/)
    expect(getMockAttempt('att-s')?.status).toBe('IN_PROGRESS')

    server.resetHandlers()
    await user.click(screen.getByRole('button', { name: 'Nộp bài' }))
    await user.click(await screen.findByRole('button', { name: 'Xác nhận nộp' }))
    expect(await screen.findByText('Trang kết quả')).toBeInTheDocument()
    expect(getMockAttempt('att-s')?.status).toBe('AWAITING_GRADING')
    expect(getMockAttempt('att-s')?.answers.q1?.selectedOptionIds).toEqual(['q1-o1'])
    expect(sessionStorage.getItem(queueStorageKey('att-s'))).toBeNull()
  })

  it('cảnh báo vượt số từ không chặn nộp (M-21)', async () => {
    const user = userEvent.setup()
    seedAttempt({ id: 'att-w' })
    renderPage('att-w')
    const essay = await screen.findByRole('textbox', { name: /daily routine/ })
    await user.click(essay)
    await user.paste(Array.from({ length: 55 }, () => 'word').join(' '))
    expect(screen.getByText(/Vượt giới hạn số từ/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Nộp bài' }))
    const dialog = await screen.findByRole('dialog')
    expect(dialog).toHaveTextContent(/vượt giới hạn số từ/)
    await user.click(within(dialog).getByRole('button', { name: 'Xác nhận nộp' }))
    expect(await screen.findByText('Trang kết quả')).toBeInTheDocument()
  })

  it('hết giờ: gửi phần còn trong hàng đợi rồi nộp và sang trang kết quả', async () => {
    const now = Date.now()
    seedAttempt({
      id: 'att-e',
      startedAt: new Date(now - 20 * 60_000).toISOString(),
      deadlineAt: new Date(now - 1_000).toISOString(),
    })
    sessionStorage.setItem(
      queueStorageKey('att-e'),
      JSON.stringify({ q3: { selectedOptionIds: ['q3-o1'] } }),
    )
    renderPage('att-e')
    expect(await screen.findByText('Trang kết quả')).toBeInTheDocument()
    expect(getMockAttempt('att-e')?.answers.q3?.selectedOptionIds).toEqual(['q3-o1'])
    expect(getMockAttempt('att-e')?.status).not.toBe('IN_PROGRESS')
  })

  it('hết giờ khi mất mạng vẫn nộp (không chờ hàng đợi rỗng)', async () => {
    const now = Date.now()
    seedAttempt({
      id: 'att-e2',
      startedAt: new Date(now - 20 * 60_000).toISOString(),
      deadlineAt: new Date(now - 1_000).toISOString(),
    })
    sessionStorage.setItem(queueStorageKey('att-e2'), JSON.stringify({ q3: { textAnswer: 'x' } }))
    networkDown()
    renderPage('att-e2')
    expect(await screen.findByText('Trang kết quả')).toBeInTheDocument()
    expect(getMockAttempt('att-e2')?.status).not.toBe('IN_PROGRESS')
  })

  it('đánh dấu từ chưa hiểu trong lúc làm, không lộ đúng sai', async () => {
    const user = userEvent.setup()
    seedAttempt({ id: 'att-m', unknownWords: { q8: ['harbour'] } })
    renderPage('att-m')
    const toggle = await screen.findByRole('button', { name: 'Đánh dấu từ chưa hiểu' })
    expect(screen.getByText('harbour').tagName).toBe('MARK')
    expect(toggle).toHaveAttribute('aria-pressed', 'false')
    await user.click(toggle)
    expect(toggle).toHaveAttribute('aria-pressed', 'true')
    await user.click(screen.getByRole('button', { name: 'fresh' }))
    await waitFor(() =>
      expect(getMockAttempt('att-m')?.unknownWords.q8).toEqual(['harbour', 'fresh']),
    )
    expect(screen.queryByText(/Trên B2|Đáp án đúng/)).toBeNull()
    // Đánh dấu từ trong lựa chọn không chọn đáp án đó
    await user.click(screen.getByRole('button', { name: 'enormous' }))
    expect(screen.getByRole('checkbox', { name: 'enormous' })).not.toBeChecked()
  })

  it('422 khi lưu: báo "Chưa lưu được câu X — lỗi", giữ câu, không nộp khi còn giờ (review B3b F2)', async () => {
    const user = userEvent.setup()
    seedAttempt({ id: 'att-422' })
    server.use(
      http.put('*/api/v1/attempts/:id/answers/:questionId', ({ params }) =>
        params.questionId === 'q1'
          ? HttpResponse.json(
              { status: 422, code: 'VALIDATION_FAILED', detail: 'Câu trả lời không hợp lệ.' },
              { status: 422 },
            )
          : new HttpResponse(null, { status: 204 }),
      ),
    )
    renderPage('att-422')
    await screen.findByRole('timer')
    await user.click(within(question(1)).getByRole('radio', { name: 'at' }))
    const failures = await screen.findByRole('alert', { name: 'Câu chưa lưu được' })
    expect(failures).toHaveTextContent('Chưa lưu được câu 1 — Câu trả lời không hợp lệ.')
    expect(screen.getByRole('status')).not.toHaveTextContent('Đã lưu')
    expect(screen.getByRole('status')).toHaveTextContent('Có câu chưa lưu được')
    expect(JSON.parse(sessionStorage.getItem(queueStorageKey('att-422')) ?? '{}')).toEqual({
      q1: { selectedOptionIds: ['q1-o1'] },
    })

    await user.click(screen.getByRole('button', { name: 'Nộp bài' }))
    const dialog = await screen.findByRole('dialog')
    expect(dialog).toHaveTextContent(/Còn 1 câu trả lời chưa lưu/)
    await user.click(within(dialog).getByRole('button', { name: 'Xác nhận nộp' }))
    expect(await screen.findByText(/Chưa nộp được vì còn câu trả lời chưa lưu/)).toBeInTheDocument()
    expect(getMockAttempt('att-422')?.status).toBe('IN_PROGRESS')
  })

  it('chế độ đánh dấu: nút từ không nằm trong <label>, lựa chọn vẫn có tên (review B3b F9)', async () => {
    const user = userEvent.setup()
    seedAttempt({ id: 'att-f9' })
    const { container } = renderPage('att-f9')
    await user.click(await screen.findByRole('button', { name: 'Đánh dấu từ chưa hiểu' }))
    expect(screen.getByRole('button', { name: 'enormous' })).toBeInTheDocument()
    expect(container.querySelectorAll('label button')).toHaveLength(0)
    expect(screen.getByRole('checkbox', { name: 'enormous' })).toBeInTheDocument()
    // Tắt chế độ đánh dấu: chạm vào chữ của lựa chọn lại chọn được đáp án
    await user.click(screen.getByRole('button', { name: 'Đánh dấu từ chưa hiểu' }))
    expect(container.querySelectorAll('label button')).toHaveLength(0)
    await user.click(within(question(1)).getByText('at'))
    expect(within(question(1)).getByRole('radio', { name: 'at' })).toBeChecked()
  })
})
