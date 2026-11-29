import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest'
import { cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http } from 'msw'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider, useQuery } from '@tanstack/react-query'
import { setAccessToken } from '@/lib/api/client'
import { getAttempt } from '@/lib/api/tests'
import {
  getMockAttempt,
  MOCK_STUDENT_ID,
  resetTestsTakingMock,
  seedAttempt,
  testsTakingHandlers,
} from '@/mocks/handlers/tests-taking'
import { useUnknownWords } from './useUnknownWords'
import { WordMarkerText } from './WordMarker'
import { tokenize } from './wordTokens'

// FR-S30, S-US3.11, research R-21: đánh dấu từ chưa hiểu, lưu theo câu.
const server = setupServer(...testsTakingHandlers)
let puts: { url: string; body: unknown }[] = []

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
beforeEach(() => {
  resetTestsTakingMock()
  setAccessToken(`mock-token-${MOCK_STUDENT_ID}`)
  puts = []
  // Ghi lại request rồi để handler của tests-taking xử lý tiếp (resolver không trả gì)
  server.use(
    http.put('*/api/v1/attempts/:id/questions/:questionId/unknown-words', async ({ request }) => {
      puts.push({ url: request.url, body: await request.clone().json() })
    }),
  )
})
afterEach(() => {
  cleanup()
  server.resetHandlers()
})
afterAll(() => {
  setAccessToken(null)
  server.close()
})

const PASSAGE = 'Tom lives near the harbour. He buys fresh fish!'

function Loaded({
  attemptId,
  initial,
}: {
  attemptId: string
  initial: Record<string, string[]> | undefined
}) {
  const marker = useUnknownWords(attemptId, initial, { debounceMs: 1000 })
  return (
    <>
      <div data-testid="q1">
        <WordMarkerText
          text="She is good at English."
          marked={marker.markedSet('q1')}
          onToggle={(w) => marker.toggle('q1', w)}
          active
        />
      </div>
      <div data-testid="q8">
        <WordMarkerText
          text={PASSAGE}
          marked={marker.markedSet('q8')}
          onToggle={(w) => marker.toggle('q8', w)}
          active
        />
      </div>
    </>
  )
}

function Harness({ attemptId }: { attemptId: string }) {
  const query = useQuery({ queryKey: ['attempt', attemptId], queryFn: () => getAttempt(attemptId) })
  if (!query.data) return <p>Đang tải</p>
  return <Loaded attemptId={attemptId} initial={query.data.unknownWords} />
}

function renderHarness(attemptId: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <Harness attemptId={attemptId} />
    </QueryClientProvider>,
  )
}

describe('tokenize', () => {
  it('tách từ, bỏ dấu câu, giữ dấu nháy trong từ, đưa về chữ thường', () => {
    const tokens = tokenize('Hello, world! It’s Tom\'s "big" day... (well-known)')
    expect(tokens.filter((t) => t.word).map((t) => t.word)).toEqual([
      'hello',
      'world',
      "it's",
      "tom's",
      'big',
      'day',
      'well',
      'known',
    ])
    // Ghép lại đủ văn bản gốc (không mất ký tự nào khi hiển thị)
    expect(tokens.map((t) => t.text).join('')).toBe(
      'Hello, world! It’s Tom\'s "big" day... (well-known)',
    )
    expect(tokenize('7:15 — ?!')).toEqual([{ text: '7:15 — ?!', word: null }])
  })

  it('cùng quy tắc "từ đã hiển thị" với backend (PaperWords, review B3b F5)', () => {
    // Gạch nối tách thành hai từ; từ có chữ có dấu (tiếng Việt, café) không bấm được, không cắt dở
    const text = 'A well-known café, Tom’s day. Việt Nam naïve'
    expect(
      tokenize(text)
        .filter((t) => t.word)
        .map((t) => t.word),
    ).toEqual(['a', 'well', 'known', "tom's", 'day', 'nam'])
    expect(
      tokenize(text)
        .map((t) => t.text)
        .join(''),
    ).toBe(text)
  })
})

describe('WordMarker (S-US3.11)', () => {
  it('chạm để đánh dấu / bỏ, gửi cả danh sách của câu một lần sau debounce', async () => {
    const user = userEvent.setup()
    seedAttempt({ id: 'att-w1' })
    renderHarness('att-w1')
    const q8 = within(await screen.findByTestId('q8'))

    await user.click(q8.getByRole('button', { name: 'harbour' }))
    await user.click(q8.getByRole('button', { name: 'fresh' }))
    expect(q8.getByRole('button', { name: 'harbour' })).toHaveAttribute('aria-pressed', 'true')
    // Dấu câu không thành nút
    expect(q8.queryByRole('button', { name: '!' })).toBeNull()

    await waitFor(() => expect(puts).toHaveLength(1))
    expect(puts[0].url).toMatch(/attempts\/att-w1\/questions\/q8\/unknown-words$/)
    expect(puts[0].body).toEqual({ words: ['harbour', 'fresh'] })

    await user.click(q8.getByRole('button', { name: 'fresh' }))
    expect(q8.getByRole('button', { name: 'fresh' })).toHaveAttribute('aria-pressed', 'false')
    await waitFor(() => expect(puts).toHaveLength(2))
    expect(puts[1].body).toEqual({ words: ['harbour'] })
    expect(getMockAttempt('att-w1')?.unknownWords).toEqual({ q8: ['harbour'] })
    // Không hiện bất kỳ thông tin mức/đúng sai nào trong lúc làm
    expect(screen.queryByText(/B2|Trên B2|đúng|sai/)).toBeNull()
  })

  it('đánh dấu bằng bàn phím (Tab rồi Enter / Space)', async () => {
    const user = userEvent.setup()
    seedAttempt({ id: 'att-w2' })
    renderHarness('att-w2')
    const q1 = within(await screen.findByTestId('q1'))
    q1.getByRole('button', { name: 'She' }).focus()
    await user.tab()
    expect(q1.getByRole('button', { name: 'is' })).toHaveFocus()
    await user.keyboard('{Enter}')
    expect(q1.getByRole('button', { name: 'is' })).toHaveAttribute('aria-pressed', 'true')
    await user.keyboard(' ')
    expect(q1.getByRole('button', { name: 'is' })).toHaveAttribute('aria-pressed', 'false')
  })

  it('giữ sau khi tải lại trang, dùng được cả khi lượt đã nộp (trang kết quả)', async () => {
    const user = userEvent.setup()
    seedAttempt({ id: 'att-w3', status: 'COMPLETED', submittedAt: new Date().toISOString() })
    const first = renderHarness('att-w3')
    const q1 = within(await screen.findByTestId('q1'))
    await user.click(q1.getByRole('button', { name: 'English' }))
    await waitFor(() => expect(getMockAttempt('att-w3')?.unknownWords).toEqual({ q1: ['english'] }))
    first.unmount()

    renderHarness('att-w3')
    const again = within(await screen.findByTestId('q1'))
    expect(again.getByRole('button', { name: 'English' })).toHaveAttribute('aria-pressed', 'true')
    expect(again.getByRole('button', { name: 'good' })).toHaveAttribute('aria-pressed', 'false')
  })

  it('rời trang khi còn thay đổi chưa gửi thì gửi ngay', async () => {
    const user = userEvent.setup()
    seedAttempt({ id: 'att-w4' })
    const view = renderHarness('att-w4')
    const q1 = within(await screen.findByTestId('q1'))
    await user.click(q1.getByRole('button', { name: 'good' }))
    view.unmount()
    await waitFor(() => expect(getMockAttempt('att-w4')?.unknownWords).toEqual({ q1: ['good'] }))
  })

  it('khi tắt chế độ đánh dấu: chữ thường, từ đã đánh dấu vẫn được tô', () => {
    render(<WordMarkerText text="Tom lives near the harbour." marked={new Set(['harbour'])} />)
    expect(screen.queryByRole('button')).toBeNull()
    expect(screen.getByText('harbour').tagName).toBe('MARK')
  })
})
