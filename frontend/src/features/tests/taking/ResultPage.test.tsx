import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest'
import { cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes } from 'react-router'
import { setAccessToken } from '@/lib/api/client'
import type { AttemptResult } from '@/lib/api/types'
import {
  getMockAttempt,
  MOCK_PAPER,
  MOCK_STUDENT_ID,
  resetTestsTakingMock,
  seedAttempt,
  testsTakingHandlers,
} from '@/mocks/handlers/tests-taking'
import { aiHandlers } from '@/mocks/handlers/ai'
import ResultPage from './ResultPage'

// FR-S17, FR-S20, FR-S30, FR-S31; S-US3.5, S-US3.11 AC2, S-US3.12.
const server = setupServer(...testsTakingHandlers, ...aiHandlers)

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
beforeEach(() => {
  resetTestsTakingMock()
  setAccessToken(`mock-token-${MOCK_STUDENT_ID}`)
})
afterEach(() => {
  cleanup()
  server.resetHandlers()
})
afterAll(() => {
  setAccessToken(null)
  server.close()
})

const one = (id: string) => ({ selectedOptionIds: [id], textAnswer: null })

/** q1 đúng, q2 và q3 sai (cùng chủ đề Giới từ), còn lại đúng; tự luận chưa chấm. */
function seedSubmitted(extra: Parameters<typeof seedAttempt>[0] | object = {}) {
  return seedAttempt({
    id: 'att-r',
    status: 'AWAITING_GRADING',
    submittedAt: '2026-11-25T03:20:00Z',
    answers: {
      q1: one('q1-o1'),
      q2: one('q2-o1'),
      q3: one('q3-o3'),
      q4: { selectedOptionIds: ['q4-o1', 'q4-o2'], textAnswer: null },
      q5: one('q5-o1'),
      q6: one('q6-o1'),
      q7: one('q7-o1'),
      q8: one('q8-o2'),
      q9: one('q9-o2'),
      q10: { selectedOptionIds: null, textAnswer: 'I get up early and go to work.' },
    },
    ...extra,
  })
}

function renderPage(id = 'att-r') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[`/student/attempts/${id}/result`]}>
        <Routes>
          <Route path="/student/attempts/:id/result" element={<ResultPage />} />
          <Route path="/student/attempts/:id" element={<p>Trang làm bài</p>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('ResultPage', () => {
  it('bảng kỹ năng: Đang chờ chấm, Chưa đánh giá, mức tổng và ghi chú sơ bộ', async () => {
    seedSubmitted()
    renderPage()
    const table = await screen.findByRole('table', { name: 'Kết quả theo kỹ năng' })
    expect(within(table).getByRole('row', { name: /Viết/ })).toHaveTextContent('Đang chờ chấm')
    expect(within(table).getByRole('row', { name: /Nói/ })).toHaveTextContent('Chưa đánh giá')
    expect(within(table).getByRole('row', { name: /Nghe/ })).toHaveTextContent(/2\s*\/\s*2/)
    expect(screen.getByText('Mức tổng tham khảo')).toBeInTheDocument()
    expect(
      screen.getByText(/kết quả sơ bộ, chưa phải kiểm tra đầu vào chính thức/i),
    ).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Yêu cầu tư vấn' })).toHaveAttribute(
      'href',
      '/student/consultation',
    )
    expect(screen.getByRole('link', { name: 'Xem gói mở bán' })).toHaveAttribute(
      'href',
      '/student/offerings',
    )
  })

  it('hiện câu trả lời của người làm nhưng không hiện đáp án đúng với lượt PLACEMENT (FR-S20)', async () => {
    // Phòng thủ: kể cả khi backend lỡ gửi correctOptionIds, trang không hiện với PLACEMENT
    server.use(http.get('*/api/v1/attempts/:id', () => HttpResponse.json(leakyResult('PLACEMENT'))))
    renderPage()
    await screen.findByRole('table', { name: 'Kết quả theo kỹ năng' })
    expect(screen.queryByText(/Đáp án đúng/)).toBeNull()
    expect(screen.queryByText(/Giải thích/)).toBeNull()
    const work = screen.getByRole('region', { name: 'Bài làm của bạn' })
    expect(within(work).getByRole('radio', { name: 'at' })).toBeChecked()
    expect(within(work).getByDisplayValue('I get up early and go to work.')).toBeInTheDocument()
  })

  it('lượt ASSIGNMENT có cho xem đáp án thì hiện đáp án đúng và giải thích', async () => {
    server.use(
      http.get('*/api/v1/attempts/:id', () => HttpResponse.json(leakyResult('ASSIGNMENT'))),
    )
    renderPage()
    expect(await screen.findByText('Đáp án đúng: A')).toBeInTheDocument()
    expect(screen.getByText(/Giải thích: Good at/)).toBeInTheDocument()
    expect(screen.queryByText(/kết quả sơ bộ/i)).toBeNull()
  })

  it('lượt ASSIGNMENT: điểm thang 10 là số chính, nhãn Nộp trễ, không có mức tổng CEFR (U8)', async () => {
    server.use(
      http.get('*/api/v1/attempts/:id', () =>
        HttpResponse.json({ ...leakyResult('ASSIGNMENT'), late: true, score10: 7.2 }),
      ),
    )
    renderPage()
    expect(await screen.findByText('Điểm thang 10')).toBeInTheDocument()
    expect(screen.getByText('7,2/10')).toBeInTheDocument()
    expect(screen.getByText('Nộp trễ')).toBeInTheDocument()
    expect(screen.queryByText('Mức tổng tham khảo')).toBeNull()
    expect(screen.getByRole('table', { name: 'Kết quả theo kỹ năng' })).toBeInTheDocument()
  })

  it('bài "Cả hai" được giao: câu trắc nghiệm không có điểm từng câu (points null) thì không hiện dòng điểm, câu tự luận vẫn có (review U8 F1)', async () => {
    server.use(
      http.get('*/api/v1/attempts/:id', () => {
        const r = leakyResult('ASSIGNMENT')
        return HttpResponse.json({
          ...r,
          answers: r.answers.map(({ correctOptionIds: _c, explanation: _e, ...a }) =>
            a.questionId === 'q1' ? { ...a, points: null } : a,
          ),
        })
      }),
    )
    renderPage()
    expect(await screen.findByText('Điểm thang 10')).toBeInTheDocument()
    expect(screen.getByText('1,7/10')).toBeInTheDocument()
    const work = screen.getByRole('region', { name: 'Bài làm của bạn' })
    expect(within(work).getAllByText(/^Điểm: /)).toHaveLength(1)
    expect(within(work).getByText(/^Điểm: 3\//)).toBeInTheDocument()
    expect(within(work).queryByText('Đang chờ chấm')).toBeNull()
  })

  it('lượt ASSIGNMENT còn chờ chấm: điểm thang 10 hiện "Đang chờ chấm", không có đáp án (U8)', async () => {
    server.use(
      http.get('*/api/v1/attempts/:id', () => {
        const r = leakyResult('ASSIGNMENT')
        return HttpResponse.json({
          ...r,
          status: 'AWAITING_GRADING',
          score10: null,
          answers: r.answers.map(({ correctOptionIds: _c, explanation: _e, ...a }) => a),
        })
      }),
    )
    renderPage()
    const summary = await screen.findByText('Điểm thang 10')
    expect(summary.nextElementSibling).toHaveTextContent('Đang chờ chấm')
    expect(screen.queryByText(/Đáp án đúng/)).toBeNull()
  })

  it('phần Chẩn đoán: tỷ lệ theo loại kiến thức, chủ đề yếu, mức từ vựng, từ đã đánh dấu theo mức', async () => {
    seedSubmitted({ unknownWords: { q9: ['catch'], q8: ['harbour'] } })
    renderPage()
    const diag = await screen.findByRole('region', { name: 'Chẩn đoán' })
    const knowledge = within(diag).getByRole('list', { name: 'Theo loại kiến thức' })
    expect(within(knowledge).getByText('Ngữ pháp').closest('li')).toHaveTextContent(/1\s*\/\s*3/)
    expect(within(knowledge).getByText('Từ vựng').closest('li')).toHaveTextContent(/3\s*\/\s*3/)
    expect(within(knowledge).getByText('Hiểu nghĩa')).toBeInTheDocument()

    const weak = within(diag).getByRole('list', { name: 'Chủ đề yếu' })
    expect(
      within(weak)
        .getAllByRole('listitem')
        .map((li) => li.textContent),
    ).toEqual(['Giới từ — sai 2/3'])

    const vocab = within(diag).getByRole('group', { name: 'Từ vựng' })
    expect(vocab).toHaveTextContent(/Mức từ vựng ước lượng\s*B1/)
    expect(vocab).toHaveTextContent(/Câu Từ vựng đúng\s*3\/3/)

    const words = within(diag).getByRole('group', { name: 'Từ đã đánh dấu' })
    expect(within(words).getByRole('list', { name: 'A2' })).toHaveTextContent('catch')
    expect(within(words).getByRole('list', { name: 'B2' })).toHaveTextContent('harbour')
  })

  it('đánh dấu thêm từ sau khi nộp: lưu và cập nhật mức từ vựng (S-US3.11 AC2)', async () => {
    const user = userEvent.setup()
    seedSubmitted()
    renderPage()
    const diag = await screen.findByRole('region', { name: 'Chẩn đoán' })
    const vocab = within(diag).getByRole('group', { name: 'Từ vựng' })
    expect(vocab).toHaveTextContent(/Mức từ vựng ước lượng\s*B2/)
    expect(within(diag).getByText(/chưa đánh dấu từ nào/)).toBeInTheDocument()

    const work = screen.getByRole('region', { name: 'Bài làm của bạn' })
    // "harbour" có ở đoạn đọc (gắn với câu 8) và đề câu 9; chạm vào chỗ trong đoạn đọc
    await user.click(within(work).getAllByRole('button', { name: 'harbour' })[0])
    await waitFor(() => expect(getMockAttempt('att-r')?.unknownWords).toEqual({ q8: ['harbour'] }))
    await waitFor(() => expect(vocab).toHaveTextContent(/Mức từ vựng ước lượng\s*B1/))
    const words = within(diag).getByRole('group', { name: 'Từ đã đánh dấu' })
    expect(within(words).getByRole('list', { name: 'B2' })).toHaveTextContent('harbour')
  })

  it('lượt ASSIGNMENT cũng đánh dấu được từ chưa hiểu ở trang kết quả (FR-S30, T253)', async () => {
    const saved: unknown[] = []
    server.use(
      http.get('*/api/v1/attempts/:id', () => HttpResponse.json(leakyResult('ASSIGNMENT'))),
      http.put('*/api/v1/attempts/:id/questions/:questionId/unknown-words', async ({ request }) => {
        const body = (await request.json()) as { words: string[] }
        saved.push(body)
        return HttpResponse.json({
          words: body.words.map((word) => ({ word, cefr: 'A1' })),
          vocabLevel: null,
        })
      }),
    )
    const user = userEvent.setup()
    renderPage()
    const work = await screen.findByRole('region', { name: 'Bài làm của bạn' })
    expect(within(work).getByText(/Chạm vào từ bạn chưa hiểu/)).toBeInTheDocument()
    await user.click(within(work).getAllByRole('button', { name: 'good' })[0])
    await waitFor(() => expect(saved).toEqual([{ words: ['good'] }]))
  })

  it('bài không có câu Từ vựng (vocabCorrect null) vẫn hiện chẩn đoán, không vỡ trang', async () => {
    const result: AttemptResult = {
      ...leakyResult('PLACEMENT'),
      answers: leakyResult('PLACEMENT').answers.map(
        ({ correctOptionIds: _c, explanation: _e, ...a }) => ({ ...a, points: null }),
      ),
      diagnosis: {
        knowledge: [{ knowledge: 'GRAMMAR', earned: 1, max: 1 }],
        weakTopics: [],
        vocabLevel: null,
        vocabCorrect: null,
        unknownWords: [],
      },
    }
    server.use(http.get('*/api/v1/attempts/:id', () => HttpResponse.json(result)))
    renderPage('att-x')
    const diag = await screen.findByRole('region', { name: 'Chẩn đoán' })
    const vocab = within(diag).getByRole('group', { name: 'Từ vựng' })
    expect(vocab).toHaveTextContent(/Câu Từ vựng đúng\s*Bài không có câu Từ vựng/)
    expect(vocab).toHaveTextContent(/Mức từ vựng ước lượng\s*Chưa đủ dữ liệu/)
    // Không viết cứng ngưỡng của cấu hình (review B3b F8)
    expect(within(diag).getByText(/Chưa thấy chủ đề yếu rõ rệt/).textContent).not.toMatch(
      /\d|một nửa/,
    )
  })

  it('không đạt A1 thì hiện "Dưới A1"', async () => {
    seedAttempt({
      id: 'att-low',
      status: 'COMPLETED',
      submittedAt: '2026-11-25T03:20:00Z',
      answers: { q1: one('q1-o2'), q8: one('q8-o1') },
      grades: { q10: { points: 0, comment: 'Chưa đủ ý' } },
    })
    renderPage('att-low')
    const overall = await screen.findByText('Mức tổng tham khảo')
    expect(overall.parentElement).toHaveTextContent('Dưới A1')
    expect(screen.getByText(/Nhận xét: Chưa đủ ý/)).toBeInTheDocument()
  })

  it('lượt còn mở thì chuyển sang trang làm bài', async () => {
    seedAttempt({ id: 'att-open' })
    renderPage('att-open')
    expect(await screen.findByText('Trang làm bài')).toBeInTheDocument()
  })

  it('hiển thị mục tiêu (Aim) đã chọn và sinh lộ trình AI kèm gói gợi ý ngay trên trang kết quả', async () => {
    const user = userEvent.setup()
    seedSubmitted({
      aim: {
        goalType: 'IELTS',
        targetCefr: 'B2',
        targetLabel: 'IELTS 6.5',
        selfLevel: 'ELEMENTARY',
        weeklyHours: 5,
      },
    })
    renderPage()

    expect(await screen.findByText(/Mục tiêu bạn đã chọn/i)).toBeInTheDocument()
    expect(screen.getByText('IELTS 6.5')).toBeInTheDocument()
    expect(screen.getByText(/Đích CEFR: B2/i)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /Sinh lộ trình AI & gợi ý gói/i }))

    expect(await screen.findByText(/Lộ trình đề xuất: A2 → B2/i)).toBeInTheDocument()
    const pkgList = await screen.findByRole('list', { name: 'Gói học AI gợi ý' })
    expect(within(pkgList).getByText(/IELTS 24 buổi/i)).toBeInTheDocument()
    expect(within(pkgList).getByText(/Khớp mục tiêu IELTS/i)).toBeInTheDocument()
  })
})

function leakyResult(source: 'PLACEMENT' | 'ASSIGNMENT'): AttemptResult {
  return {
    id: 'att-x',
    source,
    testTitle: 'Bài kiểm tra',
    paper: { ...MOCK_PAPER, groups: [MOCK_PAPER.groups[0], MOCK_PAPER.groups[7]] },
    status: 'COMPLETED',
    submittedAt: '2026-11-25T03:20:00Z',
    late: false,
    skills: [{ skill: 'GRAMMAR_VOCAB', earned: 1, max: 1, pending: false, cefr: 'A1' }],
    overallCefr: 'A1',
    score: 1,
    maxScore: 6,
    score10: 1.7,
    answers: [
      {
        questionId: 'q1',
        yourAnswer: { selectedOptionIds: ['q1-o1'], textAnswer: null },
        points: 1,
        graderComment: null,
        correctOptionIds: ['q1-o1'],
        explanation: 'Good at + danh từ',
      },
      {
        questionId: 'q10',
        yourAnswer: { selectedOptionIds: null, textAnswer: 'I get up early and go to work.' },
        points: 3,
        graderComment: null,
      },
    ],
    diagnosis: null,
  }
}
