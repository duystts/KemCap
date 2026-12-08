import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { useMutation, useQuery } from '@tanstack/react-query'
import { useAuth } from '@/app/AuthProvider'
import { previewTest, scorePreview } from '@/lib/api/tests'
import type { AnswerInput, PreviewScoreResult } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { errorMessage, useApiErrorToast } from '@/components/useApiErrorToast'
import { cefrLabel, formatPoints, SKILL_LABEL } from '../shared/labels'
import { QuestionRenderer, type AnswerValue } from '../shared/QuestionRenderer'

/**
 * Xem trước và làm thử như người làm (S-US2.8): không tạo lượt làm, không giới hạn lượt nghe
 * (M-13), "Chấm thử" gọi preview/score và không lưu gì.
 */
export default function PreviewPage() {
  const { id = '' } = useParams()
  const { me } = useAuth()
  const base = me?.role === 'TEACHER' ? '/teacher' : '/admin'
  const showError = useApiErrorToast()
  const [answers, setAnswers] = useState<Record<string, AnswerValue>>({})
  const [result, setResult] = useState<PreviewScoreResult | null>(null)

  const paperQuery = useQuery({
    queryKey: ['tests', id, 'preview'],
    queryFn: () => previewTest(id),
    gcTime: 0,
    refetchOnWindowFocus: false,
  })

  const score = useMutation({
    mutationFn: () => {
      const list: AnswerInput[] = Object.entries(answers).map(([questionId, a]) => ({
        questionId,
        ...a,
      }))
      return scorePreview(id, list)
    },
    onSuccess: (r) => {
      setResult(r)
      window.scrollTo?.({ top: 0, behavior: 'smooth' })
    },
    onError: showError,
  })

  if (paperQuery.isError) {
    return (
      <p role="alert" className="text-sm text-destructive">
        {errorMessage(paperQuery.error)}
      </p>
    )
  }
  const paper = paperQuery.data
  if (!paper) return <p className="text-sm text-muted-foreground">Đang tải đề…</p>

  return (
    <div className="mx-auto max-w-3xl space-y-6 pb-16">
      <div className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm">
        Đây là bản xem trước: bạn thấy đúng như người làm bài. Làm thử và chấm thử không lưu lại gì.
      </div>
      <header className="flex flex-wrap items-start justify-between gap-3">
        <div className="space-y-1">
          <h1 className="font-serif text-2xl font-semibold">{paper.title}</h1>
          <p className="text-sm text-muted-foreground">
            {paper.durationMinutes
              ? `Thời gian làm bài ${paper.durationMinutes} phút`
              : 'Không giới hạn thời gian'}
          </p>
          {paper.description && <p className="whitespace-pre-wrap text-sm">{paper.description}</p>}
        </div>
        <Link
          to={`${base}/tests/${id}/edit`}
          className="inline-flex h-10 items-center rounded-[var(--radius)] border border-border bg-white px-4 text-sm font-medium hover:bg-muted"
        >
          Quay lại trình soạn
        </Link>
      </header>

      {result && <ScoreSummary result={result} onReset={() => (setResult(null), setAnswers({}))} />}

      {paper.groups.length === 0 ? (
        <p className="text-sm text-muted-foreground">Bài chưa có câu hỏi.</p>
      ) : (
        <QuestionRenderer
          paper={paper}
          value={answers}
          onChange={(questionId, answer) => setAnswers((cur) => ({ ...cur, [questionId]: answer }))}
        />
      )}

      <div className="flex justify-end gap-2">
        <Button type="button" variant="outline" onClick={() => (setAnswers({}), setResult(null))}>
          Làm lại
        </Button>
        <Button type="button" onClick={() => score.mutate()} disabled={score.isPending}>
          {score.isPending ? 'Đang chấm…' : 'Chấm thử'}
        </Button>
      </div>
    </div>
  )
}

function ScoreSummary({ result, onReset }: { result: PreviewScoreResult; onReset: () => void }) {
  return (
    <section
      aria-label="Kết quả chấm thử"
      className="space-y-3 rounded-xl border border-border bg-white p-5 shadow-sm"
    >
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h2 className="font-serif text-lg font-semibold">Kết quả chấm thử</h2>
        <Button type="button" variant="ghost" size="sm" onClick={onReset}>
          Làm lại từ đầu
        </Button>
      </div>
      <p className="text-sm">
        Trắc nghiệm: <strong>{formatPoints(result.score)}</strong> / {formatPoints(result.maxScore)}{' '}
        điểm
        {result.overallCefr && (
          <>
            {' '}
            · Mức chung <strong>{cefrLabel(result.overallCefr)}</strong>
          </>
        )}
      </p>
      <ul className="grid gap-2 text-sm sm:grid-cols-2">
        {result.skills.map((s) => (
          <li key={s.skill} className="rounded-lg bg-slate-50 px-3 py-2">
            <span className="font-medium">{SKILL_LABEL[s.skill]}</span>: {formatPoints(s.earned)}/
            {formatPoints(s.max)}
            {s.pending ? ' · có câu tự luận chờ chấm tay' : s.cefr ? ` · ${cefrLabel(s.cefr)}` : ''}
          </li>
        ))}
      </ul>
    </section>
  )
}
