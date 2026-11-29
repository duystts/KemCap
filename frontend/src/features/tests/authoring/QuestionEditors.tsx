import { useEffect, useId, useRef } from 'react'
import type { Dispatch, ReactNode, TextareaHTMLAttributes } from 'react'
import type { Cefr, TestKnowledge, TestQuestionType, TestSkill } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { cn } from '@/lib/utils'
import { KNOWLEDGE_LABEL, SKILL_LABEL } from '../shared/labels'
import { AudioUploader } from './AudioUploader'
import { useFieldIssue } from './editorIssues'
import { useTopics } from './topicsContext'
import {
  CEFR_LEVELS,
  MAX_OPTIONS,
  SKILLS,
  type EditorAction,
  type EditorGroup,
  type EditorQuestion,
} from './editorReducer'
import { SortableList } from './SortableQuestionList'

// Ô sửa tại chỗ cho từng loại câu và nhóm câu (S-US2.2–S-US2.6). Mỗi ô có `data-path` theo
// quy ước ở editorIssues.ts để danh sách lỗi nhảy tới.

const TYPE_LABEL: Record<TestQuestionType, string> = {
  SINGLE_CHOICE: 'Một đáp án',
  MULTI_CHOICE: 'Nhiều đáp án',
  ESSAY: 'Tự luận',
}

const textareaClass =
  'w-full rounded-[var(--radius)] border border-border bg-white px-3 py-2 text-sm outline-none focus:border-primary focus:ring-2 focus:ring-primary/20 aria-invalid:border-destructive'

function FieldIssue({ message }: { message?: string }) {
  if (!message) return null
  return <p className="text-xs text-destructive">{message}</p>
}

function TextArea({
  path,
  ...props
}: { path: string } & TextareaHTMLAttributes<HTMLTextAreaElement>) {
  const issue = useFieldIssue(path)
  return (
    <div className="space-y-1">
      <textarea
        data-path={path}
        aria-invalid={issue ? true : undefined}
        className={textareaClass}
        {...props}
      />
      <FieldIssue message={issue} />
    </div>
  )
}

function parseNumber(text: string): number {
  return text.trim() === '' ? Number.NaN : Number(text.replace(',', '.'))
}

function NumberField({
  path,
  label,
  value,
  onChange,
  min,
  step,
  placeholder,
  className,
}: {
  path: string
  label: string
  value: number | null
  onChange: (value: number) => void
  min?: number
  step?: number | 'any'
  placeholder?: string
  className?: string
}) {
  const id = useId()
  const issue = useFieldIssue(path)
  return (
    <div className={cn('space-y-1', className)}>
      <label htmlFor={id} className="block text-xs font-medium text-muted-foreground">
        {label}
      </label>
      <Input
        id={id}
        type="number"
        data-path={path}
        min={min}
        step={step}
        placeholder={placeholder}
        className="h-9"
        aria-invalid={issue ? true : undefined}
        value={value === null || !Number.isFinite(value) ? '' : value}
        onChange={(e) => onChange(parseNumber(e.target.value))}
      />
      <FieldIssue message={issue} />
    </div>
  )
}

function SkillSelect({
  path,
  value,
  onChange,
}: {
  path: string
  value: TestSkill
  onChange: (skill: TestSkill) => void
}) {
  const id = useId()
  const issue = useFieldIssue(path)
  return (
    <div className="space-y-1">
      <label htmlFor={id} className="block text-xs font-medium text-muted-foreground">
        Kỹ năng
      </label>
      <select
        id={id}
        data-path={path}
        aria-invalid={issue ? true : undefined}
        className="h-9 rounded-[var(--radius)] border border-border bg-white px-2 text-sm"
        value={value}
        onChange={(e) => onChange(e.target.value as TestSkill)}
      >
        {SKILLS.map((skill) => (
          <option key={skill} value={skill}>
            {SKILL_LABEL[skill]}
          </option>
        ))}
      </select>
      <FieldIssue message={issue} />
    </div>
  )
}

const selectClass =
  'h-9 rounded-[var(--radius)] border border-border bg-white px-2 text-sm aria-invalid:border-destructive'

/**
 * Nhãn chẩn đoán của câu (FR-S29, S-US2.15): mức CEFR, loại kiến thức, một hoặc nhiều chủ đề.
 * Chủ đề đã chọn hiện thành danh sách có nút Bỏ; ô "Thêm chủ đề" chỉ có chủ đề đang dùng.
 */
function LabelFields({
  path,
  number,
  question,
  onChange,
}: {
  path: string
  number: number
  question: EditorQuestion
  onChange: (patch: Pick<EditorQuestion, 'level' | 'knowledge' | 'topicIds'>) => void
}) {
  const levelId = useId()
  const knowledgeId = useId()
  const topicId = useId()
  const levelIssue = useFieldIssue(`${path}.level`)
  const knowledgeIssue = useFieldIssue(`${path}.knowledge`)
  const topicIssue = useFieldIssue(`${path}.topicIds`)
  const topics = useTopics()
  const selected = question.topicIds ?? []
  const byId = new Map(topics.map((t) => [t.id, t]))
  const addable = topics.filter((t) => t.active && !selected.includes(t.id))
  const labels = {
    level: question.level ?? null,
    knowledge: question.knowledge ?? null,
    topicIds: selected,
  }

  return (
    <fieldset className="space-y-2 rounded-[var(--radius)] border border-dashed border-border px-3 pt-1 pb-3">
      <legend className="px-1 text-xs font-medium text-muted-foreground">Nhãn chẩn đoán</legend>
      <div className="flex flex-wrap items-start gap-4">
        <div className="space-y-1">
          <label htmlFor={levelId} className="block text-xs font-medium text-muted-foreground">
            Mức CEFR
          </label>
          <select
            id={levelId}
            data-path={`${path}.level`}
            aria-invalid={levelIssue ? true : undefined}
            className={selectClass}
            value={labels.level ?? ''}
            onChange={(e) =>
              onChange({ ...labels, level: e.target.value ? (e.target.value as Cefr) : null })
            }
          >
            <option value="">Chưa chọn</option>
            {CEFR_LEVELS.map((level) => (
              <option key={level} value={level}>
                {level}
              </option>
            ))}
          </select>
          <FieldIssue message={levelIssue} />
        </div>
        <div className="space-y-1">
          <label htmlFor={knowledgeId} className="block text-xs font-medium text-muted-foreground">
            Loại kiến thức
          </label>
          <select
            id={knowledgeId}
            data-path={`${path}.knowledge`}
            aria-invalid={knowledgeIssue ? true : undefined}
            className={selectClass}
            value={labels.knowledge ?? ''}
            onChange={(e) =>
              onChange({
                ...labels,
                knowledge: e.target.value ? (e.target.value as TestKnowledge) : null,
              })
            }
          >
            <option value="">Chưa chọn</option>
            {KNOWLEDGES.map((k) => (
              <option key={k} value={k}>
                {KNOWLEDGE_LABEL[k]}
              </option>
            ))}
          </select>
          <FieldIssue message={knowledgeIssue} />
        </div>
        <div className="min-w-56 flex-1 space-y-1">
          <label htmlFor={topicId} className="block text-xs font-medium text-muted-foreground">
            Chủ đề
          </label>
          <select
            id={topicId}
            data-path={`${path}.topicIds`}
            aria-invalid={topicIssue ? true : undefined}
            className={cn(selectClass, 'w-full')}
            value=""
            disabled={addable.length === 0}
            onChange={(e) => {
              if (e.target.value) onChange({ ...labels, topicIds: [...selected, e.target.value] })
            }}
          >
            <option value="">
              {addable.length === 0 ? 'Không còn chủ đề để thêm' : 'Thêm chủ đề…'}
            </option>
            {addable.map((t) => (
              <option key={t.id} value={t.id}>
                {t.name}
              </option>
            ))}
          </select>
          {selected.length > 0 && (
            <ul aria-label={`Chủ đề của câu ${number}`} className="flex flex-wrap gap-1.5 pt-1">
              {selected.map((id) => {
                const topic = byId.get(id)
                const name = topic?.name ?? 'Chủ đề không xác định'
                return (
                  <li
                    key={id}
                    className={cn(
                      'flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-xs',
                      topic && !topic.active
                        ? 'border-destructive/40 text-destructive'
                        : 'border-primary/30 bg-primary/5',
                    )}
                  >
                    <span>
                      {name}
                      {topic && !topic.active ? ' (ngừng dùng)' : ''}
                    </span>
                    <button
                      type="button"
                      className="rounded px-1 text-muted-foreground underline-offset-2 hover:text-foreground hover:underline"
                      aria-label={`Bỏ chủ đề ${name} khỏi câu ${number}`}
                      onClick={() =>
                        onChange({ ...labels, topicIds: selected.filter((s) => s !== id) })
                      }
                    >
                      Bỏ
                    </button>
                  </li>
                )
              })}
            </ul>
          )}
          <FieldIssue message={topicIssue} />
        </div>
      </div>
    </fieldset>
  )
}

const KNOWLEDGES: TestKnowledge[] = ['GRAMMAR', 'VOCAB', 'COMPREHENSION']

interface QuestionEditorProps {
  question: EditorQuestion
  /** `groups[i].questions[j]` */
  path: string
  number: number
  dispatch: Dispatch<EditorAction>
  /** Tay kéo + Lên/Xuống từ SortableList. */
  controls?: ReactNode
  autoFocus?: boolean
}

/** Chọn trình sửa theo loại câu. */
export function QuestionEditor(props: QuestionEditorProps) {
  if (props.question.type === 'ESSAY') return <EssayEditor {...props} />
  if (props.question.type === 'MULTI_CHOICE') return <MultiChoiceEditor {...props} />
  return <SingleChoiceEditor {...props} />
}

export function SingleChoiceEditor(props: QuestionEditorProps) {
  return <ChoiceEditor {...props} />
}

export function MultiChoiceEditor(props: QuestionEditorProps) {
  return <ChoiceEditor {...props} />
}

function QuestionShell({
  question,
  path,
  number,
  dispatch,
  controls,
  autoFocus,
  children,
}: QuestionEditorProps & { children: ReactNode }) {
  const promptRef = useRef<HTMLTextAreaElement>(null)
  useEffect(() => {
    if (!autoFocus) return
    promptRef.current?.scrollIntoView?.({ block: 'center', behavior: 'smooth' })
    promptRef.current?.focus()
    dispatch({ type: 'FOCUS_HANDLED' })
  }, [autoFocus, dispatch])

  const promptIssue = useFieldIssue(`${path}.prompt`)
  const update = (patch: Parameters<typeof updateAction>[1]) =>
    dispatch(updateAction(question.key, patch))

  return (
    <article
      data-path={path}
      aria-label={`Câu ${number}`}
      className="space-y-3 rounded-xl border border-border bg-white p-4 shadow-sm"
    >
      <header className="flex flex-wrap items-center gap-2">
        <h3 className="font-serif text-base font-semibold">Câu {number}</h3>
        {question.type === 'ESSAY' ? (
          <span className="text-xs text-muted-foreground">{TYPE_LABEL.ESSAY}</span>
        ) : (
          <select
            aria-label={`Loại câu ${number}`}
            className="h-8 rounded-[var(--radius)] border border-border bg-white px-2 text-xs"
            value={question.type}
            onChange={(e) =>
              dispatch({
                type: 'CHANGE_QUESTION_TYPE',
                questionKey: question.key,
                questionType: e.target.value as 'SINGLE_CHOICE' | 'MULTI_CHOICE',
              })
            }
          >
            <option value="SINGLE_CHOICE">{TYPE_LABEL.SINGLE_CHOICE}</option>
            <option value="MULTI_CHOICE">{TYPE_LABEL.MULTI_CHOICE}</option>
          </select>
        )}
        <div className="ml-auto flex flex-wrap items-center gap-1">
          {controls}
          <Button
            type="button"
            variant="ghost"
            size="sm"
            aria-label={`Nhân bản câu ${number}`}
            onClick={() => dispatch({ type: 'DUPLICATE_QUESTION', questionKey: question.key })}
          >
            Nhân bản
          </Button>
          <Button
            type="button"
            variant="ghost"
            size="sm"
            className="text-destructive"
            aria-label={`Xóa câu ${number}`}
            onClick={() => dispatch({ type: 'REMOVE_QUESTION', questionKey: question.key })}
          >
            Xóa
          </Button>
        </div>
      </header>

      <div className="space-y-1">
        <textarea
          ref={promptRef}
          data-path={`${path}.prompt`}
          aria-label={`Nội dung câu ${number}`}
          aria-invalid={promptIssue ? true : undefined}
          placeholder="Nhập nội dung câu hỏi"
          rows={2}
          className={textareaClass}
          value={question.prompt}
          onChange={(e) => update({ prompt: e.target.value })}
        />
        <FieldIssue message={promptIssue} />
      </div>

      <div className="flex flex-wrap items-start gap-4">
        <SkillSelect
          path={`${path}.skill`}
          value={question.skill}
          onChange={(skill) => update({ skill })}
        />
        <NumberField
          path={`${path}.points`}
          label="Điểm"
          min={0}
          step="any"
          className="w-24"
          value={question.points}
          onChange={(points) => update({ points })}
        />
        {question.type === 'ESSAY' && (
          <NumberField
            path={`${path}.wordLimit`}
            label="Giới hạn số từ"
            min={1}
            step={1}
            placeholder="Không giới hạn"
            className="w-36"
            value={question.wordLimit ?? null}
            onChange={(n) => update({ wordLimit: Number.isFinite(n) ? n : null })}
          />
        )}
      </div>

      <LabelFields path={path} number={number} question={question} onChange={update} />

      {children}
    </article>
  )
}

function updateAction(
  questionKey: string,
  patch: Extract<EditorAction, { type: 'UPDATE_QUESTION' }>['patch'],
): EditorAction {
  return { type: 'UPDATE_QUESTION', questionKey, patch }
}

function ChoiceEditor(props: QuestionEditorProps) {
  const { question, path, number, dispatch } = props
  const multi = question.type === 'MULTI_CHOICE'
  const optionsIssue = useFieldIssue(`${path}.options`)
  const max = MAX_OPTIONS[question.type]

  return (
    <QuestionShell {...props}>
      <div className="space-y-2" data-path={`${path}.options`} tabIndex={-1}>
        <p className="text-xs text-muted-foreground">
          {multi
            ? 'Đánh dấu mọi đáp án đúng. Người làm phải chọn đúng toàn bộ và không chọn sai mới có điểm.'
            : 'Đánh dấu một đáp án đúng.'}
        </p>
        <SortableList
          items={question.options}
          getKey={(o) => o.key}
          itemLabel={(i) => `lựa chọn ${String.fromCharCode(65 + i)} của câu ${number}`}
          onMove={(from, to) =>
            dispatch({ type: 'MOVE_OPTION', questionKey: question.key, from, to })
          }
          className="space-y-2"
          renderItem={(option, index, controls) => {
            const letter = String.fromCharCode(65 + index)
            const textPath = `${path}.options[${index}].text`
            return (
              <OptionRow
                letter={letter}
                number={number}
                multi={multi}
                correct={option.correct}
                text={option.text}
                textPath={textPath}
                canRemove={question.options.length > 2}
                controls={controls}
                onCorrect={(correct) =>
                  dispatch({
                    type: 'SET_CORRECT',
                    questionKey: question.key,
                    optionKey: option.key,
                    correct,
                  })
                }
                onText={(text) =>
                  dispatch({
                    type: 'UPDATE_OPTION',
                    questionKey: question.key,
                    optionKey: option.key,
                    text,
                  })
                }
                onRemove={() =>
                  dispatch({
                    type: 'REMOVE_OPTION',
                    questionKey: question.key,
                    optionKey: option.key,
                  })
                }
              />
            )
          }}
        />
        <FieldIssue message={optionsIssue} />
        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={question.options.length >= max}
          onClick={() => dispatch({ type: 'ADD_OPTION', questionKey: question.key })}
        >
          Thêm lựa chọn
        </Button>
        {question.options.length >= max && (
          <span className="ml-2 text-xs text-muted-foreground">Tối đa {max} lựa chọn.</span>
        )}
      </div>
      <TextArea
        path={`${path}.explanation`}
        aria-label={`Giải thích đáp án câu ${number}`}
        placeholder="Giải thích đáp án (tùy chọn, chỉ hiện khi cho học viên xem đáp án)"
        rows={1}
        value={question.explanation ?? ''}
        onChange={(e) =>
          dispatch(updateAction(question.key, { explanation: e.target.value || null }))
        }
      />
    </QuestionShell>
  )
}

function OptionRow({
  letter,
  number,
  multi,
  correct,
  text,
  textPath,
  canRemove,
  controls,
  onCorrect,
  onText,
  onRemove,
}: {
  letter: string
  number: number
  multi: boolean
  correct: boolean
  text: string
  textPath: string
  canRemove: boolean
  controls: ReactNode
  onCorrect: (correct: boolean) => void
  onText: (text: string) => void
  onRemove: () => void
}) {
  const issue = useFieldIssue(textPath)
  return (
    <div className="space-y-1">
      <div
        className={cn(
          'flex items-center gap-2 rounded-lg border px-2 py-1.5',
          correct ? 'border-emerald-300 bg-emerald-50' : 'border-border bg-white',
        )}
      >
        <span className="w-5 text-sm font-medium text-muted-foreground">{letter}.</span>
        <Input
          data-path={textPath}
          aria-label={`Lựa chọn ${letter} của câu ${number}`}
          aria-invalid={issue ? true : undefined}
          placeholder={`Lựa chọn ${letter}`}
          className="h-9 flex-1"
          value={text}
          onChange={(e) => onText(e.target.value)}
        />
        <label className="flex shrink-0 items-center gap-1.5 text-xs">
          <input
            type={multi ? 'checkbox' : 'radio'}
            className="accent-emerald-600"
            checked={correct}
            onChange={(e) => onCorrect(multi ? e.target.checked : true)}
            aria-label={`Lựa chọn ${letter} là đáp án đúng`}
          />
          Đúng
        </label>
        {controls}
        <Button
          type="button"
          variant="ghost"
          size="sm"
          className="px-2 text-xs"
          disabled={!canRemove}
          aria-label={`Xóa lựa chọn ${letter} của câu ${number}`}
          onClick={onRemove}
        >
          Xóa
        </Button>
      </div>
      <FieldIssue message={issue} />
    </div>
  )
}

export function EssayEditor(props: QuestionEditorProps) {
  const { question, path, number, dispatch } = props
  return (
    <QuestionShell {...props}>
      <TextArea
        path={`${path}.rubric`}
        aria-label={`Hướng dẫn chấm câu ${number}`}
        placeholder="Hướng dẫn chấm (tùy chọn, chỉ người chấm thấy)"
        rows={2}
        value={question.rubric ?? ''}
        onChange={(e) => dispatch(updateAction(question.key, { rubric: e.target.value || null }))}
      />
    </QuestionShell>
  )
}

const ADD_SUB_QUESTION: [TestQuestionType, string][] = [
  ['SINGLE_CHOICE', 'Câu một đáp án'],
  ['MULTI_CHOICE', 'Câu nhiều đáp án'],
  ['ESSAY', 'Câu tự luận'],
]

/** Nhóm nghe (âm thanh + số lần nghe) hoặc nhóm đọc (đoạn văn) kèm các câu con. */
export function GroupEditor({
  group,
  groupIndex,
  label,
  firstNumber,
  dispatch,
  controls,
  focusKey,
}: {
  group: EditorGroup
  groupIndex: number
  /** Vd. "Nhóm nghe (câu 3–5)" */
  label: string
  firstNumber: number
  dispatch: Dispatch<EditorAction>
  controls?: ReactNode
  focusKey: string | null
}) {
  const path = `groups[${groupIndex}]`
  const listening = group.kind === 'LISTENING'
  const questionsIssue = useFieldIssue(`${path}.questions`)
  const audioIssue = useFieldIssue(`${path}.audioAssetId`)

  return (
    <section
      data-path={path}
      aria-label={label}
      className={cn(
        'space-y-4 rounded-xl border-2 p-4',
        listening ? 'border-blue-200 bg-blue-50/40' : 'border-emerald-200 bg-emerald-50/40',
      )}
    >
      <header className="flex flex-wrap items-center gap-2">
        <h3 className="font-serif text-lg font-semibold">{label}</h3>
        <div className="ml-auto flex flex-wrap items-center gap-1">
          {controls}
          <Button
            type="button"
            variant="ghost"
            size="sm"
            aria-label={`Nhân bản ${label.toLowerCase()}`}
            onClick={() => dispatch({ type: 'DUPLICATE_GROUP', groupKey: group.key })}
          >
            Nhân bản nhóm
          </Button>
          <Button
            type="button"
            variant="ghost"
            size="sm"
            className="text-destructive"
            aria-label={`Xóa ${label.toLowerCase()}`}
            onClick={() => dispatch({ type: 'REMOVE_GROUP', groupKey: group.key })}
          >
            Xóa nhóm
          </Button>
        </div>
      </header>

      {listening ? (
        <div className="space-y-3 rounded-lg bg-white p-3">
          <AudioUploader
            dataPath={`${path}.audioAssetId`}
            assetId={group.audioAssetId ?? null}
            onChange={(audioAssetId) =>
              dispatch({ type: 'UPDATE_GROUP', groupKey: group.key, patch: { audioAssetId } })
            }
          />
          <FieldIssue message={audioIssue} />
          <NumberField
            path={`${path}.maxPlays`}
            label="Số lần nghe tối đa"
            min={1}
            step={1}
            placeholder="Không giới hạn"
            className="w-44"
            value={group.maxPlays ?? null}
            onChange={(n) =>
              dispatch({
                type: 'UPDATE_GROUP',
                groupKey: group.key,
                patch: { maxPlays: Number.isFinite(n) ? n : null },
              })
            }
          />
          <TextArea
            path={`${path}.passage`}
            aria-label={`Lời dẫn của ${label.toLowerCase()}`}
            placeholder="Lời dẫn cho phần nghe (tùy chọn)"
            rows={2}
            value={group.passage ?? ''}
            onChange={(e) =>
              dispatch({
                type: 'UPDATE_GROUP',
                groupKey: group.key,
                patch: { passage: e.target.value },
              })
            }
          />
        </div>
      ) : (
        <TextArea
          path={`${path}.passage`}
          aria-label={`Đoạn văn của ${label.toLowerCase()}`}
          placeholder="Dán đoạn văn cho các câu đọc hiểu"
          rows={6}
          value={group.passage ?? ''}
          onChange={(e) =>
            dispatch({
              type: 'UPDATE_GROUP',
              groupKey: group.key,
              patch: { passage: e.target.value },
            })
          }
        />
      )}

      <SortableList
        items={group.questions}
        getKey={(q) => q.key}
        itemLabel={(i) => `câu ${firstNumber + i}`}
        onMove={(from, to) => dispatch({ type: 'MOVE_QUESTION', groupKey: group.key, from, to })}
        renderItem={(question, qi, qControls) => (
          <QuestionEditor
            question={question}
            path={`${path}.questions[${qi}]`}
            number={firstNumber + qi}
            dispatch={dispatch}
            controls={qControls}
            autoFocus={focusKey === question.key}
          />
        )}
      />
      <FieldIssue message={questionsIssue} />

      <div
        className="flex flex-wrap items-center gap-2"
        data-path={`${path}.questions`}
        tabIndex={-1}
      >
        <span className="text-xs text-muted-foreground">Thêm vào nhóm:</span>
        {ADD_SUB_QUESTION.map(([type, text]) => (
          <Button
            key={type}
            type="button"
            variant="outline"
            size="sm"
            onClick={() =>
              dispatch({ type: 'ADD_QUESTION_TO_GROUP', groupKey: group.key, questionType: type })
            }
          >
            {text}
          </Button>
        ))}
      </div>
    </section>
  )
}
