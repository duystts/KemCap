import type {
  Cefr,
  TestDraft,
  TestDraftGroup,
  TestDraftOption,
  TestDraftQuestion,
  TestGroupKind,
  TestQuestionType,
  TestSkill,
} from '@/lib/api/types'

// State của trình soạn (002 U4, R-15, NFR-UX-01): cây nháp kèm key nội bộ cho React/dnd-kit,
// ngăn xếp hoàn tác trong bộ nhớ phiên. Hàm thuần, test ở editorReducer.test.ts.

export type AddKind = 'SINGLE_CHOICE' | 'MULTI_CHOICE' | 'ESSAY' | 'LISTENING' | 'READING'

export interface EditorOption extends TestDraftOption {
  key: string
}

export interface EditorQuestion extends Omit<TestDraftQuestion, 'options'> {
  key: string
  options: EditorOption[]
}

export interface EditorGroup extends Omit<TestDraftGroup, 'questions'> {
  key: string
  questions: EditorQuestion[]
}

export interface EditorDraft extends Omit<TestDraft, 'groups'> {
  groups: EditorGroup[]
}

/** `nextKey`: key của mục đứng ngay sau lúc xóa, để khôi phục đúng chỗ kể cả khi hoàn tác không theo thứ tự. */
type UndoBody =
  | { kind: 'group'; label: string; index: number; nextKey: string | null; group: EditorGroup }
  | {
      kind: 'question'
      label: string
      groupKey: string
      index: number
      nextKey: string | null
      question: EditorQuestion
    }
  | {
      kind: 'option'
      label: string
      questionKey: string
      index: number
      nextKey: string | null
      option: EditorOption
    }

/** Mục hoàn tác; `id` để nút Hoàn tác trên từng thông báo khôi phục đúng mục của nó. */
export type UndoEntry = UndoBody & { id: string }

export interface EditorState {
  draft: EditorDraft | null
  undo: UndoEntry[]
  /** Tăng sau mỗi thay đổi nội dung; hook tự lưu theo dõi số này. */
  revision: number
  /** Key của câu vừa thêm để trình soạn đưa focus tới. */
  focusKey: string | null
}

export type MetaPatch = Partial<
  Pick<EditorDraft, 'title' | 'description' | 'durationMinutes' | 'cefrBands' | 'shuffleOptions'>
>
export type GroupPatch = Partial<Pick<EditorGroup, 'passage' | 'audioAssetId' | 'maxPlays'>>
export type QuestionPatch = Partial<
  Pick<
    EditorQuestion,
    | 'prompt'
    | 'skill'
    | 'points'
    | 'explanation'
    | 'rubric'
    | 'wordLimit'
    | 'level'
    | 'knowledge'
    | 'topicIds'
  >
>

export type EditorAction =
  | { type: 'LOAD'; draft: TestDraft }
  | { type: 'ADD_ITEM'; kind: AddKind }
  | { type: 'ADD_QUESTION_TO_GROUP'; groupKey: string; questionType: TestQuestionType }
  | { type: 'UPDATE_META'; patch: MetaPatch }
  | { type: 'UPDATE_GROUP'; groupKey: string; patch: GroupPatch }
  | { type: 'UPDATE_QUESTION'; questionKey: string; patch: QuestionPatch }
  | {
      type: 'CHANGE_QUESTION_TYPE'
      questionKey: string
      questionType: 'SINGLE_CHOICE' | 'MULTI_CHOICE'
    }
  | { type: 'ADD_OPTION'; questionKey: string }
  | { type: 'UPDATE_OPTION'; questionKey: string; optionKey: string; text: string }
  | { type: 'SET_CORRECT'; questionKey: string; optionKey: string; correct: boolean }
  | { type: 'REMOVE_OPTION'; questionKey: string; optionKey: string }
  | { type: 'MOVE_GROUP'; from: number; to: number }
  | { type: 'MOVE_QUESTION'; groupKey: string; from: number; to: number }
  | { type: 'MOVE_OPTION'; questionKey: string; from: number; to: number }
  | { type: 'DUPLICATE_QUESTION'; questionKey: string }
  | { type: 'DUPLICATE_GROUP'; groupKey: string }
  | { type: 'REMOVE_QUESTION'; questionKey: string }
  | { type: 'REMOVE_GROUP'; groupKey: string }
  /** Không có `id`: hoàn tác mục mới nhất; có `id`: đúng mục đó (nút trên thông báo). */
  | { type: 'UNDO'; id?: string }
  | { type: 'FOCUS_HANDLED' }

export const CEFR_BAND_LEVELS = ['A2', 'B1', 'B2', 'C1', 'C2'] as const

/** Kiểm bảng ngưỡng CEFR phía client (S-US2.13): 5 số nguyên 1–100, tăng dần. */
export function cefrBandsProblem(bands: number[]): string | null {
  if (bands.length !== 5) return 'Cần đủ 5 ngưỡng (A2, B1, B2, C1, C2).'
  for (let i = 0; i < bands.length; i++) {
    const b = bands[i]
    if (!Number.isInteger(b) || b < 1 || b > 100) {
      return `Ngưỡng ${CEFR_BAND_LEVELS[i]} phải là số nguyên từ 1 đến 100.`
    }
    if (i > 0 && b <= bands[i - 1]) {
      return `Ngưỡng ${CEFR_BAND_LEVELS[i]} (${b}%) phải lớn hơn ngưỡng ${CEFR_BAND_LEVELS[i - 1]} (${bands[i - 1]}%).`
    }
  }
  return null
}

export const SKILLS: TestSkill[] = ['LISTENING', 'READING', 'GRAMMAR_VOCAB', 'WRITING', 'SPEAKING']
export const DEFAULT_CEFR_BANDS = [20, 40, 60, 75, 90]
export const MAX_OPTIONS: Record<TestQuestionType, number> = {
  SINGLE_CHOICE: 6,
  MULTI_CHOICE: 8,
  ESSAY: 0,
}
const UNDO_LIMIT = 50

export const initialEditorState: EditorState = {
  draft: null,
  undo: [],
  revision: 0,
  focusKey: null,
}

let keySeq = 0
const newKey = (prefix: string) => `${prefix}-${++keySeq}`

// ---------------------------------------------------------------------------
// Chuyển đổi với DTO của API
// ---------------------------------------------------------------------------

export function fromDraft(draft: TestDraft): EditorDraft {
  return {
    ...draft,
    groups: draft.groups.map((g) => ({
      ...g,
      key: newKey('g'),
      questions: g.questions.map((q) => ({
        ...q,
        key: newKey('q'),
        options: q.options.map((o) => ({ ...o, key: newKey('o') })),
      })),
    })),
  }
}

/** Bỏ key nội bộ; thứ tự trong mảng là thứ tự lưu (contract PUT /tests/{id}/draft). */
export function toDraft(draft: EditorDraft): TestDraft {
  return {
    title: draft.title,
    description: draft.description,
    durationMinutes: draft.durationMinutes,
    cefrBands: draft.cefrBands,
    shuffleOptions: draft.shuffleOptions,
    groups: draft.groups.map(({ key: _g, questions, ...g }) => ({
      ...g,
      questions: questions.map(({ key: _q, options, ...q }) => ({
        ...q,
        options: options.map(({ key: _o, ...o }) => o),
      })),
    })),
  }
}

// ---------------------------------------------------------------------------
// Tạo mới
// ---------------------------------------------------------------------------

function blankOption(): EditorOption {
  return { key: newKey('o'), text: '', correct: false }
}

function blankQuestion(type: TestQuestionType, skill: TestSkill): EditorQuestion {
  return {
    key: newKey('q'),
    type,
    prompt: '',
    skill,
    points: 1,
    explanation: null,
    rubric: null,
    wordLimit: null,
    options: type === 'ESSAY' ? [] : [blankOption(), blankOption()],
    level: null,
    knowledge: null,
    topicIds: [],
  }
}

function blankGroup(kind: TestGroupKind, questions: EditorQuestion[]): EditorGroup {
  return {
    key: newKey('g'),
    kind,
    passage: kind === 'SINGLE' ? null : '',
    audioAssetId: null,
    maxPlays: null,
    questions,
  }
}

function groupSkill(kind: TestGroupKind): TestSkill {
  if (kind === 'LISTENING') return 'LISTENING'
  if (kind === 'READING') return 'READING'
  return 'GRAMMAR_VOCAB'
}

function newItem(kind: AddKind): EditorGroup {
  switch (kind) {
    case 'SINGLE_CHOICE':
    case 'MULTI_CHOICE':
      return blankGroup('SINGLE', [blankQuestion(kind, 'GRAMMAR_VOCAB')])
    case 'ESSAY':
      return blankGroup('SINGLE', [blankQuestion('ESSAY', 'WRITING')])
    case 'LISTENING':
    case 'READING':
      return blankGroup(kind, [blankQuestion('SINGLE_CHOICE', groupSkill(kind))])
  }
}

function cloneQuestion(q: EditorQuestion): EditorQuestion {
  const { id: _id, ...rest } = q
  return {
    ...rest,
    key: newKey('q'),
    options: q.options.map(({ id: _oid, ...o }) => ({ ...o, key: newKey('o') })),
  }
}

function cloneGroup(g: EditorGroup): EditorGroup {
  const { id: _id, ...rest } = g
  return { ...rest, key: newKey('g'), questions: g.questions.map(cloneQuestion) }
}

// ---------------------------------------------------------------------------
// Tra cứu
// ---------------------------------------------------------------------------

function locateQuestion(draft: EditorDraft, questionKey: string): [number, number] | null {
  for (let gi = 0; gi < draft.groups.length; gi++) {
    const qi = draft.groups[gi].questions.findIndex((q) => q.key === questionKey)
    if (qi >= 0) return [gi, qi]
  }
  return null
}

/** Số thứ tự hiển thị của từng câu (liên tục qua các nhóm), theo key. */
export function questionNumbers(draft: EditorDraft): Map<string, number> {
  const map = new Map<string, number>()
  let n = 0
  for (const g of draft.groups) for (const q of g.questions) map.set(q.key, ++n)
  return map
}

const GROUP_NAME: Record<TestGroupKind, string> = {
  SINGLE: 'Câu',
  LISTENING: 'Nhóm nghe',
  READING: 'Nhóm đọc',
}

export function groupLabel(draft: EditorDraft, groupIndex: number): string {
  const group = draft.groups[groupIndex]
  if (!group) return 'Nhóm câu'
  let first = 1
  for (let i = 0; i < groupIndex; i++) first += draft.groups[i].questions.length
  const last = first + group.questions.length - 1
  if (group.kind === 'SINGLE') return `Câu ${first}`
  if (group.questions.length === 0) return GROUP_NAME[group.kind]
  const range = last > first ? `câu ${first}–${last}` : `câu ${first}`
  return `${GROUP_NAME[group.kind]} (${range})`
}

const PATH_RE = /^groups\[(\d+)\](?:\.questions\[(\d+)\])?/

/**
 * Mô tả `path` của lỗi xuất bản bằng lời (vd. `groups[1].questions[0].options` → "Câu 2").
 * Path theo chỉ số mảng của bản nháp, cùng quy ước với `data-path` trên các ô của trình soạn.
 */
export function describePath(draft: EditorDraft, path: string): string {
  const m = PATH_RE.exec(path)
  if (!m) return 'Thông tin bài'
  const gi = Number(m[1])
  if (m[2] === undefined) return groupLabel(draft, gi)
  let n = Number(m[2]) + 1
  for (let i = 0; i < gi && i < draft.groups.length; i++) n += draft.groups[i].questions.length
  return `Câu ${n}`
}

export function skillTotals(draft: EditorDraft): Record<TestSkill, number> {
  const totals: Record<TestSkill, number> = {
    LISTENING: 0,
    SPEAKING: 0,
    READING: 0,
    WRITING: 0,
    GRAMMAR_VOCAB: 0,
  }
  for (const g of draft.groups) {
    for (const q of g.questions) {
      if (Number.isFinite(q.points) && q.points > 0) {
        totals[q.skill] = Math.round((totals[q.skill] + q.points) * 100) / 100
      }
    }
  }
  return totals
}

export const CEFR_LEVELS: Cefr[] = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2']

/** Số câu theo mức CEFR (S-US2.15); `none` = câu chưa gán mức. */
export function levelCounts(draft: EditorDraft): Record<Cefr | 'none', number> {
  const counts: Record<Cefr | 'none', number> = {
    A1: 0,
    A2: 0,
    B1: 0,
    B2: 0,
    C1: 0,
    C2: 0,
    none: 0,
  }
  for (const g of draft.groups) {
    for (const q of g.questions) counts[q.level ?? 'none'] += 1
  }
  return counts
}

/** Số câu theo chủ đề (câu nhiều chủ đề tính cho mọi chủ đề), giữ thứ tự gặp lần đầu. */
export function topicCounts(draft: EditorDraft): Map<string, number> {
  const counts = new Map<string, number>()
  for (const g of draft.groups) {
    for (const q of g.questions) {
      for (const id of new Set(q.topicIds ?? [])) counts.set(id, (counts.get(id) ?? 0) + 1)
    }
  }
  return counts
}

// ---------------------------------------------------------------------------
// Reducer
// ---------------------------------------------------------------------------

function move<T>(items: T[], from: number, to: number): T[] | null {
  if (from === to || from < 0 || to < 0 || from >= items.length || to >= items.length) return null
  const next = items.slice()
  const [item] = next.splice(from, 1)
  next.splice(to, 0, item)
  return next
}

function insertAt<T>(items: T[], index: number, item: T): T[] {
  const next = items.slice()
  next.splice(Math.min(index, next.length), 0, item)
  return next
}

function withGroups(state: EditorState, groups: EditorGroup[], extra?: Partial<EditorState>) {
  return {
    ...state,
    draft: { ...state.draft!, groups },
    revision: state.revision + 1,
    ...extra,
  }
}

function mapQuestion(
  state: EditorState,
  questionKey: string,
  fn: (q: EditorQuestion) => EditorQuestion | null,
): EditorState {
  const loc = locateQuestion(state.draft!, questionKey)
  if (!loc) return state
  const [gi, qi] = loc
  const group = state.draft!.groups[gi]
  const updated = fn(group.questions[qi])
  if (!updated) return state
  const questions = group.questions.slice()
  questions[qi] = updated
  const groups = state.draft!.groups.slice()
  groups[gi] = { ...group, questions }
  return withGroups(state, groups)
}

function restoreIndex(items: { key: string }[], entry: { index: number; nextKey: string | null }) {
  const at = entry.nextKey ? items.findIndex((item) => item.key === entry.nextKey) : -1
  return at >= 0 ? at : entry.index
}

function pushUndo(undo: UndoEntry[], entry: UndoBody): UndoEntry[] {
  return [...undo, { ...entry, id: newKey('u') }].slice(-UNDO_LIMIT)
}

export function editorReducer(state: EditorState, action: EditorAction): EditorState {
  if (action.type === 'LOAD') {
    return { draft: fromDraft(action.draft), undo: [], revision: 0, focusKey: null }
  }
  const draft = state.draft
  if (!draft) return state

  switch (action.type) {
    case 'ADD_ITEM': {
      const group = newItem(action.kind)
      return withGroups(state, [...draft.groups, group], { focusKey: group.questions[0].key })
    }
    case 'ADD_QUESTION_TO_GROUP': {
      const gi = draft.groups.findIndex((g) => g.key === action.groupKey)
      if (gi < 0 || draft.groups[gi].kind === 'SINGLE') return state
      const group = draft.groups[gi]
      const question = blankQuestion(action.questionType, groupSkill(group.kind))
      const groups = draft.groups.slice()
      groups[gi] = { ...group, questions: [...group.questions, question] }
      return withGroups(state, groups, { focusKey: question.key })
    }
    case 'UPDATE_META':
      return {
        ...state,
        draft: { ...draft, ...action.patch },
        revision: state.revision + 1,
      }
    case 'UPDATE_GROUP': {
      const gi = draft.groups.findIndex((g) => g.key === action.groupKey)
      if (gi < 0) return state
      const groups = draft.groups.slice()
      groups[gi] = { ...groups[gi], ...action.patch }
      return withGroups(state, groups)
    }
    case 'UPDATE_QUESTION':
      return mapQuestion(state, action.questionKey, (q) => ({ ...q, ...action.patch }))
    case 'CHANGE_QUESTION_TYPE':
      return mapQuestion(state, action.questionKey, (q) => {
        if (q.type === 'ESSAY' || q.type === action.questionType) return null
        let seen = false
        const options =
          action.questionType === 'SINGLE_CHOICE'
            ? q.options.slice(0, MAX_OPTIONS.SINGLE_CHOICE).map((o) => {
                const correct = o.correct && !seen
                if (o.correct) seen = true
                return correct === o.correct ? o : { ...o, correct }
              })
            : q.options
        return { ...q, type: action.questionType, options }
      })
    case 'ADD_OPTION':
      return mapQuestion(state, action.questionKey, (q) =>
        q.options.length >= MAX_OPTIONS[q.type]
          ? null
          : { ...q, options: [...q.options, blankOption()] },
      )
    case 'UPDATE_OPTION':
      return mapQuestion(state, action.questionKey, (q) => ({
        ...q,
        options: q.options.map((o) =>
          o.key === action.optionKey ? { ...o, text: action.text } : o,
        ),
      }))
    case 'SET_CORRECT':
      return mapQuestion(state, action.questionKey, (q) => ({
        ...q,
        options: q.options.map((o) => {
          if (o.key === action.optionKey) return { ...o, correct: action.correct }
          if (q.type === 'SINGLE_CHOICE' && action.correct && o.correct)
            return { ...o, correct: false }
          return o
        }),
      }))
    case 'REMOVE_OPTION': {
      const loc = locateQuestion(draft, action.questionKey)
      if (!loc) return state
      const q = draft.groups[loc[0]].questions[loc[1]]
      const index = q.options.findIndex((o) => o.key === action.optionKey)
      if (index < 0) return state
      const number = questionNumbers(draft).get(q.key)
      const next = mapQuestion(state, q.key, (cur) => ({
        ...cur,
        options: cur.options.filter((o) => o.key !== action.optionKey),
      }))
      return {
        ...next,
        undo: pushUndo(state.undo, {
          kind: 'option',
          label: `Lựa chọn ${String.fromCharCode(65 + index)} của câu ${number}`,
          questionKey: q.key,
          index,
          nextKey: q.options[index + 1]?.key ?? null,
          option: q.options[index],
        }),
      }
    }
    case 'MOVE_GROUP': {
      const groups = move(draft.groups, action.from, action.to)
      return groups ? withGroups(state, groups) : state
    }
    case 'MOVE_QUESTION': {
      const gi = draft.groups.findIndex((g) => g.key === action.groupKey)
      if (gi < 0) return state
      const questions = move(draft.groups[gi].questions, action.from, action.to)
      if (!questions) return state
      const groups = draft.groups.slice()
      groups[gi] = { ...groups[gi], questions }
      return withGroups(state, groups)
    }
    case 'MOVE_OPTION': {
      const loc = locateQuestion(draft, action.questionKey)
      if (!loc) return state
      const options = move(draft.groups[loc[0]].questions[loc[1]].options, action.from, action.to)
      return options ? mapQuestion(state, action.questionKey, (q) => ({ ...q, options })) : state
    }
    case 'DUPLICATE_QUESTION': {
      const loc = locateQuestion(draft, action.questionKey)
      if (!loc) return state
      const [gi, qi] = loc
      const group = draft.groups[gi]
      if (group.kind === 'SINGLE') {
        const copy = cloneGroup(group)
        return withGroups(state, insertAt(draft.groups, gi + 1, copy), {
          focusKey: copy.questions[0].key,
        })
      }
      const copy = cloneQuestion(group.questions[qi])
      const groups = draft.groups.slice()
      groups[gi] = { ...group, questions: insertAt(group.questions, qi + 1, copy) }
      return withGroups(state, groups, { focusKey: copy.key })
    }
    case 'DUPLICATE_GROUP': {
      const gi = draft.groups.findIndex((g) => g.key === action.groupKey)
      if (gi < 0) return state
      const copy = cloneGroup(draft.groups[gi])
      return withGroups(state, insertAt(draft.groups, gi + 1, copy), {
        focusKey: copy.questions[0]?.key ?? null,
      })
    }
    case 'REMOVE_GROUP': {
      const gi = draft.groups.findIndex((g) => g.key === action.groupKey)
      if (gi < 0) return state
      const entry: UndoBody = {
        kind: 'group',
        label: groupLabel(draft, gi),
        index: gi,
        nextKey: draft.groups[gi + 1]?.key ?? null,
        group: draft.groups[gi],
      }
      return withGroups(
        state,
        draft.groups.filter((_, i) => i !== gi),
        { undo: pushUndo(state.undo, entry) },
      )
    }
    case 'REMOVE_QUESTION': {
      const loc = locateQuestion(draft, action.questionKey)
      if (!loc) return state
      const [gi, qi] = loc
      const group = draft.groups[gi]
      if (group.kind === 'SINGLE') {
        return editorReducer(state, { type: 'REMOVE_GROUP', groupKey: group.key })
      }
      const entry: UndoBody = {
        kind: 'question',
        label: `Câu ${questionNumbers(draft).get(action.questionKey)}`,
        groupKey: group.key,
        index: qi,
        nextKey: group.questions[qi + 1]?.key ?? null,
        question: group.questions[qi],
      }
      const groups = draft.groups.slice()
      groups[gi] = { ...group, questions: group.questions.filter((_, i) => i !== qi) }
      return withGroups(state, groups, { undo: pushUndo(state.undo, entry) })
    }
    case 'UNDO': {
      const at =
        action.id === undefined
          ? state.undo.length - 1
          : state.undo.findIndex((e) => e.id === action.id)
      const entry = state.undo[at]
      if (!entry) return state
      const undo = state.undo.filter((_, i) => i !== at)
      if (entry.kind === 'group') {
        return withGroups(
          state,
          insertAt(draft.groups, restoreIndex(draft.groups, entry), entry.group),
          {
            undo,
            focusKey: entry.group.questions[0]?.key ?? null,
          },
        )
      }
      if (entry.kind === 'question') {
        const gi = draft.groups.findIndex((g) => g.key === entry.groupKey)
        if (gi < 0) return { ...state, undo }
        const groups = draft.groups.slice()
        groups[gi] = {
          ...groups[gi],
          questions: insertAt(
            groups[gi].questions,
            restoreIndex(groups[gi].questions, entry),
            entry.question,
          ),
        }
        return withGroups(state, groups, { undo, focusKey: entry.question.key })
      }
      const next = mapQuestion(state, entry.questionKey, (q) => {
        // Câu một đáp án đã có đáp án đúng khác thì lựa chọn khôi phục không còn là đáp án đúng
        const clash = q.type === 'SINGLE_CHOICE' && q.options.some((o) => o.correct)
        const option =
          clash && entry.option.correct ? { ...entry.option, correct: false } : entry.option
        return { ...q, options: insertAt(q.options, restoreIndex(q.options, entry), option) }
      })
      return { ...next, undo }
    }
    case 'FOCUS_HANDLED':
      return state.focusKey === null ? state : { ...state, focusKey: null }
  }
}
