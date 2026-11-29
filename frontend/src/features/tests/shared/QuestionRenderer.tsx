import type { ReactNode } from 'react'
import type { PaperGroup, PaperQuestion, PaperView } from '@/lib/api/types'
import { cn } from '@/lib/utils'
import { formatPoints, SKILL_LABEL } from './labels'
import { MediaAudio } from './MediaAudio'
import { countWords } from './wordCount'

export interface AnswerValue {
  selectedOptionIds?: string[]
  textAnswer?: string
}

/** Vị trí của một đoạn chữ trong đề; đoạn đọc gắn với câu đầu tiên của nhóm. */
export interface TextContext {
  kind: 'prompt' | 'option' | 'passage'
  questionId: string
  groupId: string
}

export interface QuestionRendererProps {
  paper: PaperView
  value: Record<string, AnswerValue>
  onChange?: (questionId: string, answer: AnswerValue) => void
  readOnly?: boolean
  /** Trang làm bài truyền trình phát có đếm lượt nghe; mặc định nghe không giới hạn (xem trước). */
  renderAudio?: (group: PaperGroup) => ReactNode
  /** Hiển thị chữ của câu, lựa chọn, đoạn đọc (U6: đánh dấu từ chưa hiểu); mặc định chữ thường. */
  renderText?: (text: string, ctx: TextContext) => ReactNode
  /** Nội dung thêm dưới mỗi câu (U6: điểm, nhận xét ở trang kết quả). */
  renderQuestionFooter?: (question: PaperQuestion) => ReactNode
  /**
   * `renderText` đang trả phần tử bấm được (chế độ đánh dấu từ): lựa chọn không bọc trong `<label>`
   * để nút từ không nằm trong nhãn của ô chọn (HTML hợp lệ, trình đọc màn hình đọc đúng).
   */
  textInteractive?: boolean
}

/**
 * Đề bài như người làm thấy (002 U4; dùng lại ở U6, U8). Chỉ đọc các trường của `PaperView`,
 * không bao giờ hiện đáp án đúng, giải thích hay hướng dẫn chấm (SC-S05).
 */
export function QuestionRenderer({
  paper,
  value,
  onChange,
  readOnly,
  renderAudio,
  renderText,
  renderQuestionFooter,
  textInteractive = false,
}: QuestionRendererProps) {
  // Số thứ tự câu đầu tiên của mỗi nhóm (đánh số liên tục qua các nhóm)
  const firstNumbers = paper.groups.reduce<number[]>(
    (acc, _group, i) => [...acc, i === 0 ? 1 : acc[i - 1] + paper.groups[i - 1].questions.length],
    [],
  )
  return (
    <div className="space-y-6">
      {paper.groups.map((group, gi) => {
        const items = group.questions.map((question, qi) => {
          return (
            <QuestionItem
              key={question.id}
              number={firstNumbers[gi] + qi}
              question={question}
              answer={value[question.id]}
              readOnly={readOnly}
              textInteractive={textInteractive}
              onChange={(answer) => onChange?.(question.id, answer)}
              renderText={(text, kind) =>
                renderText
                  ? renderText(text, { kind, questionId: question.id, groupId: group.id })
                  : text
              }
              footer={renderQuestionFooter?.(question)}
            />
          )
        })
        if (group.kind === 'SINGLE') return <div key={group.id}>{items}</div>
        return (
          <section
            key={group.id}
            aria-label={group.kind === 'LISTENING' ? 'Nhóm câu nghe' : 'Nhóm câu đọc'}
            className="space-y-4 rounded-xl border border-border bg-white p-5"
          >
            <h3 className="font-serif text-base font-semibold">
              {group.kind === 'LISTENING' ? 'Phần nghe' : 'Phần đọc'}
            </h3>
            {group.kind === 'LISTENING' && group.audioAssetId && (
              <div className="space-y-1">
                {renderAudio ? (
                  renderAudio(group)
                ) : (
                  <MediaAudio assetId={group.audioAssetId} label="Âm thanh của phần nghe" />
                )}
              </div>
            )}
            {group.passage && (
              <div className="whitespace-pre-wrap rounded-lg bg-slate-50 p-4 text-sm leading-relaxed">
                {renderText && group.questions[0]
                  ? renderText(group.passage, {
                      kind: 'passage',
                      questionId: group.questions[0].id,
                      groupId: group.id,
                    })
                  : group.passage}
              </div>
            )}
            <div className="space-y-4">{items}</div>
          </section>
        )
      })}
    </div>
  )
}

function QuestionItem({
  number,
  question,
  answer,
  readOnly,
  textInteractive,
  onChange,
  renderText,
  footer,
}: {
  number: number
  question: PaperQuestion
  answer: AnswerValue | undefined
  readOnly?: boolean
  textInteractive?: boolean
  onChange: (answer: AnswerValue) => void
  renderText: (text: string, kind: 'prompt' | 'option') => ReactNode
  footer?: ReactNode
}) {
  const titleId = `paper-q-${question.id}`
  const heading = (
    <div id={titleId} className="flex flex-wrap items-baseline gap-x-2">
      <span className="font-semibold">Câu {number}.</span>
      <span className="whitespace-pre-wrap">{renderText(question.prompt, 'prompt')}</span>
      <span className="text-xs text-muted-foreground">
        ({formatPoints(question.points)} điểm · {SKILL_LABEL[question.skill]})
      </span>
    </div>
  )

  if (question.type === 'ESSAY') {
    const text = answer?.textAnswer ?? ''
    const words = countWords(text)
    const over = question.wordLimit != null && words > question.wordLimit
    return (
      <div className="space-y-2">
        {heading}
        <textarea
          aria-labelledby={titleId}
          className="min-h-32 w-full rounded-[var(--radius)] border border-border bg-white p-3 text-sm outline-none focus:border-primary focus:ring-2 focus:ring-primary/20"
          value={text}
          readOnly={readOnly}
          onChange={(e) => onChange({ textAnswer: e.target.value })}
        />
        <p className={cn('text-xs', over ? 'text-destructive' : 'text-muted-foreground')}>
          <span>
            {question.wordLimit != null ? `${words}/${question.wordLimit} từ` : `${words} từ`}
          </span>
          {over && <span> · Vượt giới hạn số từ, hãy rút gọn bài viết.</span>}
        </p>
        {footer}
      </div>
    )
  }

  const multi = question.type === 'MULTI_CHOICE'
  const selected = answer?.selectedOptionIds ?? []
  const toggle = (optionId: string, checked: boolean) => {
    if (!multi) return onChange({ selectedOptionIds: [optionId] })
    const next = checked
      ? [...selected.filter((id) => id !== optionId), optionId]
      : selected.filter((id) => id !== optionId)
    onChange({ selectedOptionIds: next })
  }

  return (
    <div role={multi ? 'group' : 'radiogroup'} aria-labelledby={titleId} className="space-y-2">
      {heading}
      {multi && <p className="text-xs text-muted-foreground">Chọn tất cả đáp án phù hợp.</p>}
      <div className="space-y-1.5">
        {question.options.map((option, i) => {
          const content = (
            <>
              <input
                type={multi ? 'checkbox' : 'radio'}
                name={`paper-${question.id}`}
                className="mt-0.5 accent-primary"
                checked={selected.includes(option.id)}
                disabled={readOnly}
                onChange={(e) => toggle(option.id, e.target.checked)}
                aria-label={option.text}
              />
              <span className="w-5 shrink-0 font-medium text-muted-foreground">
                {String.fromCharCode(65 + i)}.
              </span>
              <span className="whitespace-pre-wrap">{renderText(option.text, 'option')}</span>
            </>
          )
          const className =
            'flex items-start gap-3 rounded-lg border border-border bg-white px-3 py-2 text-sm has-checked:border-primary has-checked:bg-indigo-50'
          // Chế độ đánh dấu từ: chữ của lựa chọn là các nút → không đặt trong <label>
          return textInteractive ? (
            <div key={option.id} className={className}>
              {content}
            </div>
          ) : (
            <label key={option.id} className={cn(className, 'cursor-pointer hover:bg-slate-50')}>
              {content}
            </label>
          )
        })}
      </div>
      {footer}
    </div>
  )
}
