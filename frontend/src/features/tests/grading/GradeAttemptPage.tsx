import { useMemo, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { useAuth } from '@/app/AuthProvider'
import { ApiError } from '@/lib/api/client'
import { getAttemptForGrading, gradeAnswer } from '@/lib/api/tests'
import type { AttemptResult, GradingQuestion, WordCefr } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { ERROR_MESSAGES, errorMessage, useApiErrorToast } from '@/components/useApiErrorToast'
import { cn } from '@/lib/utils'
import { formatPoints, SKILL_LABEL } from '../shared/labels'
import { QuestionRenderer } from '../shared/QuestionRenderer'
import { answerValues } from '../shared/answerValues'
import {
  AnswerFooter,
  AnswersWithoutPaper,
  DiagnosisSection,
  ResultSummary,
} from '../shared/ResultSections'
import { WordMarkerText } from '../shared/WordMarker'
import { countWords } from '../shared/wordCount'

/**
 * Bài làm của một lượt cho nhân sự (FR-S18, FR-S19, FR-S31; S-US3.6, S-US3.9): kết quả, chẩn đoán
 * và toàn bộ câu trả lời (chỉ đọc, không có đáp án đúng của test đầu vào). Giáo vụ và giáo viên được
 * giao chấm thấy thêm form chấm từng câu tự luận kèm hướng dẫn chấm; điểm trong `0..điểm câu` kiểm ở
 * form và ở server (POINTS_OUT_OF_RANGE). Giáo viên phụ trách chỉ xem (review B3b F3).
 */
export default function GradeAttemptPage() {
  const { attemptId = '' } = useParams()
  const { me } = useAuth()
  const base = me?.role === 'TEACHER' ? '/teacher' : '/admin'
  const query = useQuery({
    queryKey: ['grading', 'attempt', attemptId],
    queryFn: () => getAttemptForGrading(attemptId),
  })

  if (query.isError) {
    return (
      <p role="alert" className="text-sm text-destructive">
        {errorMessage(query.error)}
      </p>
    )
  }
  const view = query.data
  if (!view) return <p className="text-sm text-muted-foreground">Đang tải bài làm…</p>

  const canGrade =
    me?.role === 'ADMIN' || (me?.role === 'TEACHER' && !!me.id && view.graderId === me.id)
  const result = view.result ?? null

  return (
    <div className="mx-auto max-w-3xl space-y-5 pb-16">
      {canGrade ? (
        <Link to={`${base}/grading`} className="text-sm text-primary hover:underline">
          Về danh sách chấm
        </Link>
      ) : (
        <Link
          to={`${base}/students/${view.studentId}`}
          className="text-sm text-primary hover:underline"
        >
          Về hồ sơ học viên
        </Link>
      )}
      <header className="space-y-1">
        <h1 className="font-serif text-2xl font-semibold">
          {canGrade ? 'Chấm bài của' : 'Bài làm của'} {view.studentName}
        </h1>
        <p className="text-sm text-muted-foreground">
          {view.testTitle} · {view.source === 'PLACEMENT' ? 'Test đầu vào' : 'Bài được giao'}
          {view.submittedAt && ` · nộp lúc ${new Date(view.submittedAt).toLocaleString('vi-VN')}`}
        </p>
      </header>

      {!canGrade && (
        <p className="text-sm text-muted-foreground">
          Bạn đang xem ở chế độ chỉ đọc. Chỉ giáo vụ hoặc giáo viên được giao chấm mới chấm được bài
          này.
        </p>
      )}
      {view.audioIssueReported && (
        <p className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm">
          Người làm đã báo lỗi âm thanh trong lúc làm bài. Cân nhắc khi đánh giá phần nghe.
        </p>
      )}
      {view.status === 'COMPLETED' && (
        <p className="rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm">
          Đã chấm xong lượt làm này.
        </p>
      )}
      {view.status === 'IN_PROGRESS' && (
        <p className="text-sm text-muted-foreground">
          Học viên đang làm bài. Kết quả có sau khi nộp.
        </p>
      )}

      {result && <StaffResult result={result} />}

      {canGrade && (
        <section aria-labelledby="grade-essays" className="space-y-4">
          <h2 id="grade-essays" className="font-serif text-xl font-semibold">
            Chấm tự luận
          </h2>
          {view.essays.length === 0 ? (
            <p className="text-sm text-muted-foreground">Lượt làm này không có câu tự luận.</p>
          ) : (
            view.essays.map((essay, i) => (
              <EssayGrader
                key={essay.questionId}
                attemptId={attemptId}
                index={i + 1}
                essay={essay}
              />
            ))
          )}
        </section>
      )}

      {result && <StaffAnswers result={result} />}
    </div>
  )
}

/** Mức tổng, kỹ năng và chẩn đoán (chỉ đọc). */
function StaffResult({ result }: { result: AttemptResult }) {
  const diagnosis = result.diagnosis ?? null
  const wordLevels = useMemo<Record<string, WordCefr>>(
    () => Object.fromEntries((diagnosis?.unknownWords ?? []).map((w) => [w.word, w.cefr])),
    [diagnosis],
  )
  const markedWords = useMemo(
    () =>
      [
        ...new Set([
          ...Object.values(result.unknownWords ?? {}).flat(),
          ...(diagnosis?.unknownWords ?? []).map((w) => w.word),
        ]),
      ].sort(),
    [result.unknownWords, diagnosis],
  )
  const isPlacement = result.source === 'PLACEMENT'
  return (
    <section aria-labelledby="staff-result" className="space-y-4">
      <h2 id="staff-result" className="font-serif text-xl font-semibold">
        Kết quả
      </h2>
      {isPlacement && (
        <p className="text-sm text-muted-foreground">
          Kết quả sơ bộ của test thử, chưa phải kiểm tra đầu vào chính thức.
        </p>
      )}
      <ResultSummary result={result} />
      {isPlacement && diagnosis && (
        <DiagnosisSection
          diagnosis={diagnosis}
          vocabLevel={diagnosis.vocabLevel}
          markedWords={markedWords}
          wordLevels={wordLevels}
          audience="staff"
        />
      )}
    </section>
  )
}

/** Toàn bộ câu trả lời của người làm, từ đã đánh dấu được tô; không có đáp án đúng. */
function StaffAnswers({ result }: { result: AttemptResult }) {
  const marked = useMemo(
    () =>
      Object.fromEntries(
        Object.entries(result.unknownWords ?? {}).map(([id, words]) => [id, new Set(words)]),
      ),
    [result.unknownWords],
  )
  return (
    <section aria-labelledby="staff-answers" className="space-y-3">
      <h2 id="staff-answers" className="font-serif text-xl font-semibold">
        Bài làm của học viên
      </h2>
      {result.paper ? (
        <QuestionRenderer
          paper={result.paper}
          value={answerValues(result.answers)}
          readOnly
          renderAudio={() => (
            <p className="text-sm text-muted-foreground">Âm thanh không phát ở trang này.</p>
          )}
          renderText={(text, ctx) => <WordMarkerText text={text} marked={marked[ctx.questionId]} />}
          renderQuestionFooter={(question) => (
            <AnswerFooter
              question={question}
              answer={result.answers.find((a) => a.questionId === question.id)}
              revealAllowed={false}
            />
          )}
        />
      ) : (
        <AnswersWithoutPaper answers={result.answers} />
      )}
    </section>
  )
}

function parsePoints(raw: string): number | null {
  const normalized = raw.trim().replace(',', '.')
  if (!normalized || !/^\d+(\.\d+)?$/.test(normalized)) return null
  return Number(normalized)
}

function EssayGrader({
  attemptId,
  index,
  essay,
}: {
  attemptId: string
  index: number
  essay: GradingQuestion
}) {
  const queryClient = useQueryClient()
  const showError = useApiErrorToast()
  const [points, setPoints] = useState(essay.points != null ? formatPoints(essay.points) : '')
  const [comment, setComment] = useState(essay.comment ?? '')
  const [fieldError, setFieldError] = useState<string | null>(null)
  const words = countWords(essay.textAnswer ?? '')
  const over = essay.wordLimit != null && words > essay.wordLimit
  const max = formatPoints(essay.maxPoints)
  const idBase = `essay-${essay.questionId}`

  const save = useMutation({
    mutationFn: (value: number) =>
      gradeAnswer(attemptId, essay.questionId, {
        points: value,
        comment: comment.trim() || undefined,
      }),
    onSuccess: () => {
      toast.success('Đã lưu điểm.')
      void queryClient.invalidateQueries({ queryKey: ['grading'] })
    },
    onError: (error) => {
      if (error instanceof ApiError && error.code === 'POINTS_OUT_OF_RANGE') {
        setFieldError(ERROR_MESSAGES.POINTS_OUT_OF_RANGE)
        return
      }
      showError(error)
    },
  })

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    const value = parsePoints(points)
    if (value == null || value < 0 || value > essay.maxPoints) {
      setFieldError(`Điểm phải từ 0 đến ${max}.`)
      return
    }
    setFieldError(null)
    save.mutate(value)
  }

  return (
    <section
      aria-label={`Câu tự luận ${index}`}
      className="space-y-4 rounded-xl border border-border bg-white p-5"
    >
      <div className="space-y-1">
        <h2 className="font-semibold">
          Câu tự luận {index}{' '}
          <span className="text-sm font-normal text-muted-foreground">
            ({max} điểm · {SKILL_LABEL[essay.skill]})
          </span>
        </h2>
        <p className="whitespace-pre-wrap">{essay.prompt}</p>
      </div>

      {essay.rubric && (
        <div className="rounded-lg bg-muted/50 p-3 text-sm">
          <p className="font-medium">Hướng dẫn chấm</p>
          <p className="whitespace-pre-wrap">{essay.rubric}</p>
        </div>
      )}

      <div className="space-y-1">
        <p className="text-sm font-medium">Bài viết của học viên</p>
        <div className="whitespace-pre-wrap rounded-lg border border-border p-3 text-sm">
          {essay.textAnswer?.trim() ? (
            essay.textAnswer
          ) : (
            <span className="text-muted-foreground">Không trả lời</span>
          )}
        </div>
        <p className={cn('text-xs', over ? 'text-destructive' : 'text-muted-foreground')}>
          <span>{essay.wordLimit != null ? `${words}/${essay.wordLimit} từ` : `${words} từ`}</span>
          {over && <span> · Vượt giới hạn số từ</span>}
        </p>
      </div>

      <form onSubmit={onSubmit} className="space-y-3" noValidate>
        <div className="space-y-1">
          <label htmlFor={`${idBase}-points`} className="text-sm font-medium">
            Điểm (0–{max})
          </label>
          <input
            id={`${idBase}-points`}
            inputMode="decimal"
            className="block h-10 w-32 rounded-[var(--radius)] border border-border bg-white px-3 text-sm outline-none focus:border-primary focus:ring-2 focus:ring-primary/20"
            value={points}
            aria-invalid={fieldError ? true : undefined}
            aria-describedby={fieldError ? `${idBase}-error` : undefined}
            onChange={(e) => {
              setPoints(e.target.value)
              setFieldError(null)
            }}
          />
          {fieldError && (
            <p id={`${idBase}-error`} className="text-sm text-destructive">
              {fieldError}
            </p>
          )}
        </div>
        <div className="space-y-1">
          <label htmlFor={`${idBase}-comment`} className="text-sm font-medium">
            Nhận xét
          </label>
          <textarea
            id={`${idBase}-comment`}
            className="min-h-20 w-full rounded-[var(--radius)] border border-border bg-white p-3 text-sm outline-none focus:border-primary focus:ring-2 focus:ring-primary/20"
            value={comment}
            onChange={(e) => setComment(e.target.value)}
          />
        </div>
        <Button type="submit" disabled={save.isPending}>
          {save.isPending ? 'Đang lưu…' : 'Lưu điểm'}
        </Button>
      </form>
    </section>
  )
}
