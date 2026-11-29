import { describe, expect, it } from 'vitest'
import type { TestDraft } from '@/lib/api/types'
import {
  cefrBandsProblem,
  describePath,
  editorReducer,
  fromDraft,
  initialEditorState,
  levelCounts,
  questionNumbers,
  skillTotals,
  toDraft,
  topicCounts,
  type EditorAction,
  type EditorState,
} from './editorReducer'

const EMPTY: TestDraft = {
  description: null,
  durationMinutes: null,
  cefrBands: [20, 40, 60, 75, 90],
  shuffleOptions: false,
  groups: [],
}

function run(actions: EditorAction[], start: TestDraft = EMPTY): EditorState {
  return actions.reduce(
    editorReducer,
    editorReducer(initialEditorState, { type: 'LOAD', draft: start }),
  )
}

const prompts = (s: EditorState) => s.draft!.groups.flatMap((g) => g.questions.map((q) => q.prompt))

describe('editorReducer — thêm câu một thao tác (NFR-UX-01)', () => {
  it('thêm câu một đáp án: nhóm SINGLE, GRAMMAR_VOCAB, 1 điểm, 2 lựa chọn trống', () => {
    const s = run([{ type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' }])
    expect(s.draft!.groups).toHaveLength(1)
    const g = s.draft!.groups[0]
    expect(g.kind).toBe('SINGLE')
    expect(g.questions).toHaveLength(1)
    const q = g.questions[0]
    expect(q).toMatchObject({
      type: 'SINGLE_CHOICE',
      skill: 'GRAMMAR_VOCAB',
      points: 1,
      prompt: '',
    })
    expect(q.options.map((o) => [o.text, o.correct])).toEqual([
      ['', false],
      ['', false],
    ])
    expect(s.revision).toBe(1)
    expect(s.focusKey).toBe(q.key)
  })

  it('thêm câu nhiều đáp án: MULTI_CHOICE, GRAMMAR_VOCAB, 1 điểm, 2 lựa chọn trống', () => {
    const q = run([{ type: 'ADD_ITEM', kind: 'MULTI_CHOICE' }]).draft!.groups[0].questions[0]
    expect(q).toMatchObject({ type: 'MULTI_CHOICE', skill: 'GRAMMAR_VOCAB', points: 1 })
    expect(q.options).toHaveLength(2)
  })

  it('thêm câu tự luận: không có lựa chọn, kỹ năng Viết', () => {
    const q = run([{ type: 'ADD_ITEM', kind: 'ESSAY' }]).draft!.groups[0].questions[0]
    expect(q).toMatchObject({ type: 'ESSAY', skill: 'WRITING', points: 1, wordLimit: null })
    expect(q.options).toEqual([])
  })

  it('thêm nhóm nghe và nhóm đọc: mỗi nhóm có sẵn một câu con một đáp án theo kỹ năng của nhóm', () => {
    const s = run([
      { type: 'ADD_ITEM', kind: 'LISTENING' },
      { type: 'ADD_ITEM', kind: 'READING' },
    ])
    const [listening, reading] = s.draft!.groups
    expect(listening).toMatchObject({ kind: 'LISTENING', audioAssetId: null, maxPlays: null })
    expect(listening.questions[0]).toMatchObject({ type: 'SINGLE_CHOICE', skill: 'LISTENING' })
    expect(reading).toMatchObject({ kind: 'READING', passage: '' })
    expect(reading.questions[0]).toMatchObject({ type: 'SINGLE_CHOICE', skill: 'READING' })
    expect(reading.questions[0].options).toHaveLength(2)
  })

  it('thêm câu con vào nhóm', () => {
    let s = run([{ type: 'ADD_ITEM', kind: 'READING' }])
    const groupKey = s.draft!.groups[0].key
    s = editorReducer(s, { type: 'ADD_QUESTION_TO_GROUP', groupKey, questionType: 'ESSAY' })
    expect(s.draft!.groups[0].questions.map((q) => q.type)).toEqual(['SINGLE_CHOICE', 'ESSAY'])
    expect(s.draft!.groups[0].questions[1].skill).toBe('READING')
  })
})

describe('editorReducer — nhân bản, xóa và hoàn tác', () => {
  it('nhân bản câu đứng riêng: bản sao ngay bên dưới, sửa độc lập, không mang id', () => {
    let s = run([
      { type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' },
      { type: 'ADD_ITEM', kind: 'ESSAY' },
    ])
    const q = s.draft!.groups[0].questions[0]
    s = editorReducer(s, { type: 'UPDATE_QUESTION', questionKey: q.key, patch: { prompt: 'Gốc' } })
    s = editorReducer(s, { type: 'DUPLICATE_QUESTION', questionKey: q.key })
    expect(prompts(s)).toEqual(['Gốc', 'Gốc', ''])
    const copy = s.draft!.groups[1].questions[0]
    expect(copy.key).not.toBe(q.key)
    expect(copy.id).toBeUndefined()
    expect(copy.options[0].key).not.toBe(q.options[0].key)
    s = editorReducer(s, {
      type: 'UPDATE_QUESTION',
      questionKey: copy.key,
      patch: { prompt: 'Sao' },
    })
    expect(prompts(s)).toEqual(['Gốc', 'Sao', ''])
  })

  it('nhân bản câu con trong nhóm: chèn ngay sau trong cùng nhóm', () => {
    let s = run([{ type: 'ADD_ITEM', kind: 'LISTENING' }])
    const g = s.draft!.groups[0]
    s = editorReducer(s, { type: 'ADD_QUESTION_TO_GROUP', groupKey: g.key, questionType: 'ESSAY' })
    s = editorReducer(s, { type: 'DUPLICATE_QUESTION', questionKey: g.questions[0].key })
    expect(s.draft!.groups).toHaveLength(1)
    expect(s.draft!.groups[0].questions.map((q) => q.type)).toEqual([
      'SINGLE_CHOICE',
      'SINGLE_CHOICE',
      'ESSAY',
    ])
  })

  it('xóa câu rồi hoàn tác khôi phục đúng vị trí, giữ thay đổi làm sau khi xóa', () => {
    let s = run([
      { type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' },
      { type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' },
      { type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' },
    ])
    const keys = s.draft!.groups.map((g) => g.questions[0].key)
    keys.forEach((key, i) => {
      s = editorReducer(s, {
        type: 'UPDATE_QUESTION',
        questionKey: key,
        patch: { prompt: `C${i + 1}` },
      })
    })
    s = editorReducer(s, { type: 'REMOVE_QUESTION', questionKey: keys[1] })
    expect(prompts(s)).toEqual(['C1', 'C3'])
    expect(s.undo).toHaveLength(1)
    expect(s.undo[0].label).toBe('Câu 2')
    s = editorReducer(s, {
      type: 'UPDATE_QUESTION',
      questionKey: keys[2],
      patch: { prompt: 'C3 sửa' },
    })
    s = editorReducer(s, { type: 'UNDO' })
    expect(prompts(s)).toEqual(['C1', 'C2', 'C3 sửa'])
    expect(s.undo).toHaveLength(0)
    expect(s.draft!.groups[1].questions[0].key).toBe(keys[1])
  })

  it('xóa câu con trong nhóm và xóa lựa chọn đều hoàn tác được theo thứ tự ngược', () => {
    let s = run([{ type: 'ADD_ITEM', kind: 'READING' }])
    const g = s.draft!.groups[0]
    s = editorReducer(s, { type: 'ADD_QUESTION_TO_GROUP', groupKey: g.key, questionType: 'ESSAY' })
    const q0 = s.draft!.groups[0].questions[0]
    s = editorReducer(s, {
      type: 'UPDATE_OPTION',
      questionKey: q0.key,
      optionKey: q0.options[0].key,
      text: 'A',
    })
    s = editorReducer(s, {
      type: 'REMOVE_OPTION',
      questionKey: q0.key,
      optionKey: q0.options[0].key,
    })
    s = editorReducer(s, { type: 'REMOVE_QUESTION', questionKey: q0.key })
    expect(s.draft!.groups[0].questions.map((q) => q.type)).toEqual(['ESSAY'])
    s = editorReducer(s, { type: 'UNDO' })
    expect(s.draft!.groups[0].questions.map((q) => q.type)).toEqual(['SINGLE_CHOICE', 'ESSAY'])
    expect(s.draft!.groups[0].questions[0].options).toHaveLength(1)
    s = editorReducer(s, { type: 'UNDO' })
    expect(s.draft!.groups[0].questions[0].options.map((o) => o.text)).toEqual(['A', ''])
  })

  it('xóa cả nhóm rồi hoàn tác', () => {
    let s = run([
      { type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' },
      { type: 'ADD_ITEM', kind: 'LISTENING' },
      { type: 'ADD_ITEM', kind: 'ESSAY' },
    ])
    const listeningKey = s.draft!.groups[1].key
    s = editorReducer(s, { type: 'REMOVE_GROUP', groupKey: listeningKey })
    expect(s.draft!.groups.map((g) => g.kind)).toEqual(['SINGLE', 'SINGLE'])
    expect(s.undo[0].label).toBe('Nhóm nghe (câu 2)')
    s = editorReducer(s, { type: 'UNDO' })
    expect(s.draft!.groups.map((g) => g.kind)).toEqual(['SINGLE', 'LISTENING', 'SINGLE'])
  })

  it('xóa câu duy nhất trong nhóm SINGLE thì bỏ luôn nhóm', () => {
    let s = run([{ type: 'ADD_ITEM', kind: 'ESSAY' }])
    s = editorReducer(s, {
      type: 'REMOVE_QUESTION',
      questionKey: s.draft!.groups[0].questions[0].key,
    })
    expect(s.draft!.groups).toHaveLength(0)
    s = editorReducer(s, { type: 'UNDO' })
    expect(s.draft!.groups).toHaveLength(1)
  })

  it('UNDO theo id khôi phục đúng mục của thông báo đó, không phải mục mới nhất (F1)', () => {
    let s = run([
      { type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' },
      { type: 'ADD_ITEM', kind: 'MULTI_CHOICE' },
      { type: 'ADD_ITEM', kind: 'ESSAY' },
    ])
    const [a, b] = s.draft!.groups.map((g) => g.key)
    s = editorReducer(s, { type: 'REMOVE_GROUP', groupKey: a })
    const idA = s.undo[0].id
    s = editorReducer(s, { type: 'REMOVE_GROUP', groupKey: b })
    expect(s.undo.map((e) => e.id)).toHaveLength(2)
    expect(s.undo[1].id).not.toBe(idA)

    s = editorReducer(s, { type: 'UNDO', id: idA })
    expect(s.draft!.groups.map((g) => g.questions[0].type)).toEqual(['SINGLE_CHOICE', 'ESSAY'])
    expect(s.undo).toHaveLength(1)
    expect(editorReducer(s, { type: 'UNDO', id: idA })).toBe(s)
    s = editorReducer(s, { type: 'UNDO' })
    expect(s.draft!.groups.map((g) => g.questions[0].type)).toEqual([
      'SINGLE_CHOICE',
      'MULTI_CHOICE',
      'ESSAY',
    ])
  })

  it('hoàn tác xóa lựa chọn đúng vào câu một đáp án đã có đáp án đúng khác: không tạo 2 đáp án đúng (F10)', () => {
    let s = run([{ type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' }])
    const q = s.draft!.groups[0].questions[0]
    const [o1, o2] = q.options
    s = editorReducer(s, {
      type: 'SET_CORRECT',
      questionKey: q.key,
      optionKey: o1.key,
      correct: true,
    })
    s = editorReducer(s, { type: 'ADD_OPTION', questionKey: q.key })
    s = editorReducer(s, { type: 'REMOVE_OPTION', questionKey: q.key, optionKey: o1.key })
    s = editorReducer(s, {
      type: 'SET_CORRECT',
      questionKey: q.key,
      optionKey: o2.key,
      correct: true,
    })
    s = editorReducer(s, { type: 'UNDO' })
    const opts = s.draft!.groups[0].questions[0].options
    expect(opts.map((o) => o.key)).toEqual([o1.key, o2.key, opts[2].key])
    expect(opts.filter((o) => o.correct).map((o) => o.key)).toEqual([o2.key])
  })

  it('đổi Nhiều đáp án sang Một đáp án không giữ quá một đáp án đúng (F10)', () => {
    let s = run([{ type: 'ADD_ITEM', kind: 'MULTI_CHOICE' }])
    const q = s.draft!.groups[0].questions[0]
    s = editorReducer(s, { type: 'ADD_OPTION', questionKey: q.key })
    for (const o of s.draft!.groups[0].questions[0].options) {
      s = editorReducer(s, {
        type: 'SET_CORRECT',
        questionKey: q.key,
        optionKey: o.key,
        correct: true,
      })
    }
    s = editorReducer(s, {
      type: 'CHANGE_QUESTION_TYPE',
      questionKey: q.key,
      questionType: 'SINGLE_CHOICE',
    })
    expect(s.draft!.groups[0].questions[0].options.filter((o) => o.correct)).toHaveLength(1)
  })

  it('điểm bị xóa trống được gửi là null trong bản nháp (F4, backend U3 nhận null)', () => {
    let s = run([{ type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' }])
    const q = s.draft!.groups[0].questions[0]
    s = editorReducer(s, {
      type: 'UPDATE_QUESTION',
      questionKey: q.key,
      patch: { points: Number.NaN },
    })
    const body = JSON.parse(JSON.stringify(toDraft(s.draft!)))
    expect(body.groups[0].questions[0].points).toBeNull()
  })

  it('UNDO khi ngăn xếp rỗng không đổi state', () => {
    const s = run([{ type: 'ADD_ITEM', kind: 'ESSAY' }])
    expect(editorReducer(s, { type: 'UNDO' })).toBe(s)
  })
})

describe('editorReducer — sắp xếp', () => {
  it('lên/xuống câu (nhóm cấp ngoài) và câu con trong nhóm', () => {
    let s = run([
      { type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' },
      { type: 'ADD_ITEM', kind: 'MULTI_CHOICE' },
      { type: 'ADD_ITEM', kind: 'ESSAY' },
    ])
    s = editorReducer(s, { type: 'MOVE_GROUP', from: 2, to: 0 })
    expect(s.draft!.groups.map((g) => g.questions[0].type)).toEqual([
      'ESSAY',
      'SINGLE_CHOICE',
      'MULTI_CHOICE',
    ])
    const before = s
    expect(editorReducer(s, { type: 'MOVE_GROUP', from: 0, to: -1 })).toBe(before)
    expect(editorReducer(s, { type: 'MOVE_GROUP', from: 2, to: 3 })).toBe(before)

    s = run([{ type: 'ADD_ITEM', kind: 'READING' }])
    const gk = s.draft!.groups[0].key
    s = editorReducer(s, { type: 'ADD_QUESTION_TO_GROUP', groupKey: gk, questionType: 'ESSAY' })
    s = editorReducer(s, { type: 'MOVE_QUESTION', groupKey: gk, from: 1, to: 0 })
    expect(s.draft!.groups[0].questions.map((q) => q.type)).toEqual(['ESSAY', 'SINGLE_CHOICE'])
  })

  it('lên/xuống lựa chọn', () => {
    let s = run([{ type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' }])
    const q = s.draft!.groups[0].questions[0]
    s = editorReducer(s, {
      type: 'UPDATE_OPTION',
      questionKey: q.key,
      optionKey: q.options[0].key,
      text: 'A',
    })
    s = editorReducer(s, {
      type: 'UPDATE_OPTION',
      questionKey: q.key,
      optionKey: q.options[1].key,
      text: 'B',
    })
    s = editorReducer(s, { type: 'MOVE_OPTION', questionKey: q.key, from: 1, to: 0 })
    expect(s.draft!.groups[0].questions[0].options.map((o) => o.text)).toEqual(['B', 'A'])
  })
})

describe('editorReducer — lựa chọn và đáp án đúng', () => {
  it('SINGLE chỉ giữ một đáp án đúng; MULTI giữ nhiều', () => {
    let s = run([
      { type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' },
      { type: 'ADD_ITEM', kind: 'MULTI_CHOICE' },
    ])
    const single = s.draft!.groups[0].questions[0]
    const multi = s.draft!.groups[1].questions[0]
    for (const q of [single, multi]) {
      s = editorReducer(s, {
        type: 'SET_CORRECT',
        questionKey: q.key,
        optionKey: q.options[0].key,
        correct: true,
      })
      s = editorReducer(s, {
        type: 'SET_CORRECT',
        questionKey: q.key,
        optionKey: q.options[1].key,
        correct: true,
      })
    }
    expect(s.draft!.groups[0].questions[0].options.map((o) => o.correct)).toEqual([false, true])
    expect(s.draft!.groups[1].questions[0].options.map((o) => o.correct)).toEqual([true, true])
  })

  it('đổi MULTI sang SINGLE chỉ giữ đáp án đúng đầu tiên', () => {
    let s = run([{ type: 'ADD_ITEM', kind: 'MULTI_CHOICE' }])
    const q = s.draft!.groups[0].questions[0]
    s = editorReducer(s, {
      type: 'SET_CORRECT',
      questionKey: q.key,
      optionKey: q.options[0].key,
      correct: true,
    })
    s = editorReducer(s, {
      type: 'SET_CORRECT',
      questionKey: q.key,
      optionKey: q.options[1].key,
      correct: true,
    })
    s = editorReducer(s, {
      type: 'CHANGE_QUESTION_TYPE',
      questionKey: q.key,
      questionType: 'SINGLE_CHOICE',
    })
    const after = s.draft!.groups[0].questions[0]
    expect(after.type).toBe('SINGLE_CHOICE')
    expect(after.options.map((o) => o.correct)).toEqual([true, false])
  })

  it('giới hạn số lựa chọn: SINGLE tối đa 6, MULTI tối đa 8', () => {
    let s = run([
      { type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' },
      { type: 'ADD_ITEM', kind: 'MULTI_CHOICE' },
    ])
    const [single, multi] = s.draft!.groups.map((g) => g.questions[0].key)
    for (let i = 0; i < 10; i++) {
      s = editorReducer(s, { type: 'ADD_OPTION', questionKey: single })
      s = editorReducer(s, { type: 'ADD_OPTION', questionKey: multi })
    }
    expect(s.draft!.groups[0].questions[0].options).toHaveLength(6)
    expect(s.draft!.groups[1].questions[0].options).toHaveLength(8)
  })
})

describe('tổng điểm theo kỹ năng, đánh số và chuyển đổi', () => {
  it('cộng điểm theo kỹ năng, bỏ qua điểm không hợp lệ', () => {
    let s = run([
      { type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' },
      { type: 'ADD_ITEM', kind: 'ESSAY' },
      { type: 'ADD_ITEM', kind: 'LISTENING' },
    ])
    const essay = s.draft!.groups[1].questions[0]
    s = editorReducer(s, {
      type: 'UPDATE_QUESTION',
      questionKey: essay.key,
      patch: { points: 2.5 },
    })
    const lis = s.draft!.groups[2]
    s = editorReducer(s, {
      type: 'ADD_QUESTION_TO_GROUP',
      groupKey: lis.key,
      questionType: 'MULTI_CHOICE',
    })
    s = editorReducer(s, {
      type: 'UPDATE_QUESTION',
      questionKey: s.draft!.groups[2].questions[1].key,
      patch: { points: Number.NaN },
    })
    expect(skillTotals(s.draft!)).toEqual({
      LISTENING: 1,
      SPEAKING: 0,
      READING: 0,
      WRITING: 2.5,
      GRAMMAR_VOCAB: 1,
    })
  })

  it('đánh số câu liên tục qua các nhóm và mô tả path lỗi', () => {
    const s = run([
      { type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' },
      { type: 'ADD_ITEM', kind: 'READING' },
    ])
    const gk = s.draft!.groups[1].key
    const s2 = editorReducer(s, {
      type: 'ADD_QUESTION_TO_GROUP',
      groupKey: gk,
      questionType: 'ESSAY',
    })
    const numbers = questionNumbers(s2.draft!)
    expect([...numbers.values()]).toEqual([1, 2, 3])
    expect(describePath(s2.draft!, 'groups[0].questions[0].options')).toBe('Câu 1')
    expect(describePath(s2.draft!, 'groups[1].passage')).toBe('Nhóm đọc (câu 2–3)')
    expect(describePath(s2.draft!, 'groups[1].questions[1].points')).toBe('Câu 3')
    expect(describePath(s2.draft!, 'durationMinutes')).toBe('Thông tin bài')
    expect(describePath(s2.draft!, 'groups')).toBe('Thông tin bài')
  })

  it('toDraft bỏ key nội bộ, giữ id và thứ tự', () => {
    const start: TestDraft = {
      ...EMPTY,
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
              prompt: 'P',
              skill: 'READING',
              points: 2,
              explanation: null,
              rubric: null,
              wordLimit: null,
              options: [
                { id: 'o1', text: 'a', correct: true },
                { id: 'o2', text: 'b', correct: false },
              ],
            },
          ],
        },
      ],
    }
    const s = run([], start)
    expect(s.revision).toBe(0)
    expect(toDraft(s.draft!)).toEqual(start)
    expect(toDraft(fromDraft(start))).toEqual(start)
  })
})

describe('nhãn chẩn đoán (S-US2.15, FR-S29)', () => {
  it('câu mới chưa có nhãn; UPDATE_QUESTION gán mức, loại kiến thức, chủ đề và toDraft gửi đi', () => {
    let s = run([{ type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' }])
    const q = s.draft!.groups[0].questions[0]
    expect([q.level, q.knowledge, q.topicIds]).toEqual([null, null, []])
    s = editorReducer(s, {
      type: 'UPDATE_QUESTION',
      questionKey: q.key,
      patch: { level: 'B1', knowledge: 'GRAMMAR', topicIds: ['t-gioi-tu', 't-qkd'] },
    })
    expect(s.revision).toBe(2)
    const saved = toDraft(s.draft!).groups[0].questions[0]
    expect([saved.level, saved.knowledge, saved.topicIds]).toEqual([
      'B1',
      'GRAMMAR',
      ['t-gioi-tu', 't-qkd'],
    ])
  })

  it('nhân bản câu giữ nhãn', () => {
    let s = run([{ type: 'ADD_ITEM', kind: 'ESSAY' }])
    const key = s.draft!.groups[0].questions[0].key
    s = editorReducer(s, {
      type: 'UPDATE_QUESTION',
      questionKey: key,
      patch: { level: 'A2', knowledge: 'VOCAB', topicIds: ['t1'] },
    })
    s = editorReducer(s, { type: 'DUPLICATE_QUESTION', questionKey: key })
    const copy = s.draft!.groups[1].questions[0]
    expect([copy.level, copy.knowledge, copy.topicIds]).toEqual(['A2', 'VOCAB', ['t1']])
  })

  it('đếm số câu theo mức (kể cả câu chưa gán) và theo chủ đề (câu nhiều chủ đề tính cho mỗi chủ đề)', () => {
    let s = run([
      { type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' },
      { type: 'ADD_ITEM', kind: 'SINGLE_CHOICE' },
      { type: 'ADD_ITEM', kind: 'READING' },
    ])
    const [a, b, c] = s.draft!.groups.flatMap((g) => g.questions)
    s = editorReducer(s, {
      type: 'UPDATE_QUESTION',
      questionKey: a.key,
      patch: { level: 'A1', topicIds: ['gioi-tu', 'qkd'] },
    })
    s = editorReducer(s, {
      type: 'UPDATE_QUESTION',
      questionKey: b.key,
      patch: { level: 'A1', topicIds: ['gioi-tu'] },
    })
    expect(c.level).toBeNull()
    expect(levelCounts(s.draft!)).toEqual({ A1: 2, A2: 0, B1: 0, B2: 0, C1: 0, C2: 0, none: 1 })
    expect([...topicCounts(s.draft!).entries()]).toEqual([
      ['gioi-tu', 2],
      ['qkd', 1],
    ])
  })

  it('bản nháp cũ chưa có trường nhãn vẫn đếm được', () => {
    const start: TestDraft = {
      ...EMPTY,
      groups: [
        {
          kind: 'SINGLE',
          questions: [
            {
              type: 'ESSAY',
              prompt: 'Viết',
              skill: 'WRITING',
              points: 1,
              options: [],
            },
          ],
        },
      ],
    }
    const s = run([], start)
    expect(levelCounts(s.draft!).none).toBe(1)
    expect(topicCounts(s.draft!).size).toBe(0)
  })
})

describe('cefrBandsProblem (S-US2.13)', () => {
  it('chấp nhận bảng mặc định, báo lỗi khi không tăng dần hoặc ngoài khoảng', () => {
    expect(cefrBandsProblem([20, 40, 60, 75, 90])).toBeNull()
    expect(cefrBandsProblem([20, 40, 40, 75, 90])).toMatch('B2')
    expect(cefrBandsProblem([0, 40, 60, 75, 90])).toMatch('A2')
    expect(cefrBandsProblem([20, 40, 60, 75, Number.NaN])).toMatch('C2')
  })
})
