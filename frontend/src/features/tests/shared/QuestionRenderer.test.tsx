import { useState } from 'react'
import { describe, expect, it } from 'vitest'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { PaperView } from '@/lib/api/types'
import { QuestionRenderer, type AnswerValue } from './QuestionRenderer'
import { countWords } from './wordCount'

// Cố tình nhét trường đáp án vào đề (như khi backend lỡ trả) để chắc renderer không hiện ra.
const PAPER = {
  title: 'Đề thử',
  description: 'Làm cẩn thận',
  durationMinutes: 30,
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
          prompt: 'She ___ a teacher.',
          skill: 'GRAMMAR_VOCAB',
          points: 1,
          wordLimit: null,
          explanation: 'GIẢI THÍCH BÍ MẬT',
          options: [
            { id: 'o1', text: 'is', correct: true },
            { id: 'o2', text: 'are', correct: false },
          ],
        },
      ],
    },
    {
      id: 'g2',
      kind: 'SINGLE',
      passage: null,
      audioAssetId: null,
      maxPlays: null,
      questions: [
        {
          id: 'q2',
          type: 'MULTI_CHOICE',
          prompt: 'Chọn các danh từ',
          skill: 'GRAMMAR_VOCAB',
          points: 2,
          wordLimit: null,
          options: [
            { id: 'o3', text: 'book', correct: true },
            { id: 'o4', text: 'run', correct: false },
            { id: 'o5', text: 'pen', correct: true },
          ],
        },
      ],
    },
    {
      id: 'g3',
      kind: 'SINGLE',
      passage: null,
      audioAssetId: null,
      maxPlays: null,
      questions: [
        {
          id: 'q3',
          type: 'ESSAY',
          prompt: 'Giới thiệu bản thân',
          skill: 'WRITING',
          points: 5,
          wordLimit: 5,
          rubric: 'HƯỚNG DẪN CHẤM BÍ MẬT',
          options: [],
        },
      ],
    },
    {
      id: 'g4',
      kind: 'LISTENING',
      passage: 'Nghe đoạn hội thoại',
      audioAssetId: 'asset-1',
      maxPlays: 2,
      questions: [
        {
          id: 'q4',
          type: 'SINGLE_CHOICE',
          prompt: 'Họ ở đâu?',
          skill: 'LISTENING',
          points: 1,
          wordLimit: null,
          options: [
            { id: 'o6', text: 'Trường', correct: true },
            { id: 'o7', text: 'Nhà', correct: false },
          ],
        },
      ],
    },
    {
      id: 'g5',
      kind: 'READING',
      passage: 'Tom lives in Hanoi.',
      audioAssetId: null,
      maxPlays: null,
      questions: [
        {
          id: 'q5',
          type: 'SINGLE_CHOICE',
          prompt: 'Where does Tom live?',
          skill: 'READING',
          points: 1,
          wordLimit: null,
          options: [
            { id: 'o8', text: 'Hanoi', correct: true },
            { id: 'o9', text: 'Hue', correct: false },
          ],
        },
      ],
    },
  ],
} as unknown as PaperView

function Harness({ readOnly }: { readOnly?: boolean }) {
  const [value, setValue] = useState<Record<string, AnswerValue>>({})
  return (
    <QuestionRenderer
      paper={PAPER}
      value={value}
      readOnly={readOnly}
      onChange={(id, answer) => setValue((v) => ({ ...v, [id]: answer }))}
      renderAudio={(group) => (
        <div data-testid={`audio-${group.id}`}>Âm thanh {group.audioAssetId}</div>
      )}
    />
  )
}

describe('QuestionRenderer (002 U4, dùng lại ở U6/U8)', () => {
  it('render đủ 3 loại câu và 2 loại nhóm, đánh số liên tục', () => {
    render(<Harness />)
    expect(screen.getByRole('radiogroup', { name: /Câu 1/ })).toBeInTheDocument()
    expect(screen.getAllByRole('radio')).toHaveLength(6)
    expect(screen.getByRole('group', { name: /Câu 2/ })).toBeInTheDocument()
    expect(screen.getAllByRole('checkbox')).toHaveLength(3)
    expect(screen.getByRole('textbox', { name: /Câu 3/ })).toBeInTheDocument()
    expect(screen.getByTestId('audio-g4')).toHaveTextContent('asset-1')
    expect(screen.getByText('Nghe đoạn hội thoại')).toBeInTheDocument()
    expect(screen.getByText('Tom lives in Hanoi.')).toBeInTheDocument()
    expect(screen.getByRole('radiogroup', { name: /Câu 5/ })).toBeInTheDocument()
  })

  it('không phần tử nào hiện đáp án đúng, giải thích hay hướng dẫn chấm', () => {
    const { container } = render(<Harness />)
    expect(screen.queryByText(/BÍ MẬT/)).not.toBeInTheDocument()
    expect(screen.queryByText(/Đáp án đúng/i)).not.toBeInTheDocument()
    for (const input of screen.getAllByRole('radio').concat(screen.getAllByRole('checkbox'))) {
      expect(input).not.toBeChecked()
    }
    expect(container.innerHTML).not.toMatch(/correct/i)
  })

  it('chọn đáp án: radio chỉ một, checkbox nhiều', async () => {
    const user = userEvent.setup()
    render(<Harness />)
    const q1 = screen.getByRole('radiogroup', { name: /Câu 1/ })
    await user.click(within(q1).getByLabelText('is'))
    await user.click(within(q1).getByLabelText('are'))
    expect(within(q1).getByLabelText('are')).toBeChecked()
    expect(within(q1).getByLabelText('is')).not.toBeChecked()

    await user.click(screen.getByLabelText('book'))
    await user.click(screen.getByLabelText('pen'))
    expect(screen.getByLabelText('book')).toBeChecked()
    expect(screen.getByLabelText('pen')).toBeChecked()
  })

  it('câu tự luận đếm số từ và cảnh báo khi vượt giới hạn (M-21)', async () => {
    const user = userEvent.setup()
    render(<Harness />)
    const box = screen.getByRole('textbox', { name: /Câu 3/ })
    await user.type(box, 'I am a student')
    expect(screen.getByText('4/5 từ')).toBeInTheDocument()
    expect(screen.queryByText(/Vượt giới hạn/)).not.toBeInTheDocument()
    await user.type(box, ' in Hanoi')
    expect(screen.getByText('6/5 từ')).toBeInTheDocument()
    expect(screen.getByText(/Vượt giới hạn/)).toBeInTheDocument()
  })

  it('chế độ chỉ đọc khóa mọi ô', () => {
    render(<Harness readOnly />)
    for (const input of screen.getAllByRole('radio')) expect(input).toBeDisabled()
    expect(screen.getByRole('textbox', { name: /Câu 3/ })).toHaveAttribute('readonly')
  })

  it('countWords bỏ khoảng trắng thừa', () => {
    expect(countWords('')).toBe(0)
    expect(countWords('  hello   world \n again ')).toBe(3)
  })
})
