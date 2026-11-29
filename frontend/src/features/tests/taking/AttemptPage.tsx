import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { useMutation, useQuery } from '@tanstack/react-query'
import { ApiError } from '@/lib/api/client'
import {
  getAttempt,
  isAttemptOpen,
  recordPlay,
  reportAudioIssue,
  submitAttempt,
} from '@/lib/api/tests'
import type { AttemptView, PaperGroup, PlayResult } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { errorMessage, useApiErrorToast } from '@/components/useApiErrorToast'
import { cn } from '@/lib/utils'
import { QuestionRenderer, type AnswerValue } from '../shared/QuestionRenderer'
import { useMediaObjectUrl } from '../shared/useMediaObjectUrl'
import { markerRenderText, useUnknownWords } from '../shared/useUnknownWords'
import { countWords } from '../shared/wordCount'
import { SAVE_STATUS_LABEL, useAnswerQueue } from './useAnswerQueue'
import { formatRemaining, useServerClock } from './useServerClock'

/**
 * Trang làm bài (FR-S16, S-US3.2–S-US3.4, S-US3.11): một cột, lưới số câu cuộn ngang, đồng hồ theo
 * giờ server, chỉ báo lưu, nghe có giới hạn, báo lỗi âm thanh, đánh dấu từ chưa hiểu. Lượt đã nộp
 * thì chuyển sang trang kết quả.
 */
export default function AttemptPage() {
  const { id = '' } = useParams()
  const navigate = useNavigate()
  const query = useQuery({
    queryKey: ['attempt', id],
    queryFn: () => getAttempt(id),
    gcTime: 0,
    staleTime: Infinity,
    refetchOnWindowFocus: false,
  })
  const attempt = query.data
  const closed = attempt && !isAttemptOpen(attempt)

  useEffect(() => {
    if (closed) navigate(`/student/attempts/${id}/result`, { replace: true })
  }, [closed, id, navigate])

  if (query.isError) {
    return (
      <p role="alert" className="text-sm text-destructive">
        {errorMessage(query.error)}
      </p>
    )
  }
  if (!attempt || !isAttemptOpen(attempt)) {
    return <p className="text-sm text-muted-foreground">Đang tải bài làm…</p>
  }
  return <AttemptWorkspace key={attempt.id} attempt={attempt} />
}

function isAnswered(answer: AnswerValue | undefined): boolean {
  if (!answer) return false
  return (answer.selectedOptionIds?.length ?? 0) > 0 || !!answer.textAnswer?.trim()
}

function AttemptWorkspace({ attempt }: { attempt: AttemptView }) {
  const navigate = useNavigate()
  const resultPath = `/student/attempts/${attempt.id}/result`
  const finishing = useRef(false)
  const [confirmOpen, setConfirmOpen] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [submitError, setSubmitError] = useState<string | null>(null)
  const [expiredUnsent, setExpiredUnsent] = useState(false)
  const [markMode, setMarkMode] = useState(false)

  const goResult = useCallback(
    () => navigate(resultPath, { replace: true }),
    [navigate, resultPath],
  )
  const queue = useAnswerQueue(attempt.id, { onClosed: goResult })
  const marker = useUnknownWords(attempt.id, attempt.unknownWords)

  const [answers, setAnswers] = useState<Record<string, AnswerValue>>(() => {
    const fromServer: Record<string, AnswerValue> = {}
    for (const a of attempt.answers) {
      fromServer[a.questionId] = {
        ...(a.selectedOptionIds ? { selectedOptionIds: a.selectedOptionIds } : {}),
        ...(a.textAnswer != null ? { textAnswer: a.textAnswer } : {}),
      }
    }
    // Câu chưa kịp lưu trước khi tải lại trang mới hơn bản trên server
    return { ...fromServer, ...queue.restored }
  })

  const questions = useMemo(() => attempt.paper.groups.flatMap((g) => g.questions), [attempt])
  const numberOf = useMemo(() => new Map(questions.map((q, i) => [q.id, i + 1])), [questions])

  const submit = useCallback(
    async (force: boolean) => {
      if (finishing.current) return
      finishing.current = true
      setSubmitting(true)
      setSubmitError(null)
      const saved = await queue.flush()
      if (!saved && !force) {
        setSubmitError(
          'Chưa nộp được vì còn câu trả lời chưa lưu. Kiểm tra kết nối mạng và thông báo lỗi ở đầu trang rồi bấm nộp lại; bài làm vẫn được giữ trên máy này.',
        )
        finishing.current = false
        setSubmitting(false)
        return
      }
      try {
        await submitAttempt(attempt.id)
      } catch (error) {
        const alreadyClosed = error instanceof ApiError && error.code === 'ATTEMPT_CLOSED'
        if (!alreadyClosed) {
          if (force) {
            // Hết giờ mà chưa gửi được: hệ thống tự nộp sau khoảng ân hạn (R-12)
            setExpiredUnsent(true)
          } else {
            setSubmitError(errorMessage(error))
            finishing.current = false
          }
          setSubmitting(false)
          return
        }
      }
      queue.clear()
      goResult()
    },
    [attempt.id, goResult, queue],
  )

  const { remainingMs } = useServerClock({
    serverNow: attempt.serverNow,
    deadlineAt: attempt.deadlineAt,
    onExpire: () => void submit(true),
  })

  const onChange = (questionId: string, answer: AnswerValue) => {
    setAnswers((current) => ({ ...current, [questionId]: answer }))
    queue.enqueue(questionId, answer)
  }

  const unanswered = questions.filter((q) => !isAnswered(answers[q.id])).length
  const overLimit = questions.some(
    (q) =>
      q.type === 'ESSAY' &&
      q.wordLimit != null &&
      countWords(answers[q.id]?.textAnswer ?? '') > q.wordLimit,
  )
  const renderText = markerRenderText(marker, markMode)
  const lowTime = remainingMs != null && remainingMs <= 60_000

  if (expiredUnsent) {
    return (
      <div className="mx-auto max-w-2xl space-y-3">
        <h1 className="font-serif text-2xl font-semibold">Đã hết giờ làm bài</h1>
        <p role="alert" className="text-sm">
          Chưa gửi được bài lên hệ thống. Bài sẽ được nộp tự động với các câu đã lưu trong ít phút.
        </p>
        <Button type="button" onClick={goResult}>
          Xem kết quả
        </Button>
      </div>
    )
  }

  return (
    <div className="mx-auto w-full max-w-3xl space-y-5 pb-20">
      <header className="sticky top-0 z-10 -mx-4 space-y-3 border-b border-border bg-background/95 px-4 py-3 backdrop-blur">
        <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1">
          <h1 className="min-w-0 font-serif text-lg font-semibold sm:text-xl">
            {attempt.paper.title}
          </h1>
          <div className="flex items-center gap-3 text-sm">
            {remainingMs != null ? (
              <span className="flex items-baseline gap-1.5">
                <span className="text-muted-foreground">Còn lại</span>
                <span
                  role="timer"
                  aria-label="Thời gian còn lại"
                  className={cn(
                    'font-mono text-base font-semibold tabular-nums',
                    lowTime && 'text-destructive',
                  )}
                >
                  {formatRemaining(remainingMs)}
                </span>
              </span>
            ) : (
              <span className="text-muted-foreground">Không giới hạn thời gian</span>
            )}
          </div>
        </div>
        <nav aria-label="Danh sách câu" className="-mx-1 overflow-x-auto pb-1">
          <ol className="flex w-max gap-1.5 px-1">
            {questions.map((q, i) => {
              const done = isAnswered(answers[q.id])
              return (
                <li key={q.id}>
                  <a
                    href={`#paper-q-${q.id}`}
                    aria-label={`Câu ${i + 1}, ${done ? 'đã trả lời' : 'chưa trả lời'}`}
                    className={cn(
                      'flex h-8 min-w-8 items-center justify-center rounded-md border px-1 text-sm',
                      done
                        ? 'border-primary bg-primary text-primary-foreground'
                        : 'border-border bg-white hover:bg-muted',
                    )}
                    onClick={(event) => {
                      event.preventDefault()
                      document
                        .getElementById(`paper-q-${q.id}`)
                        ?.scrollIntoView?.({ behavior: 'smooth', block: 'center' })
                    }}
                  >
                    {i + 1}
                  </a>
                </li>
              )
            })}
          </ol>
        </nav>
        <div className="flex flex-wrap items-center justify-between gap-2 text-sm">
          <p
            role="status"
            aria-live="polite"
            className={cn(
              queue.status === 'failed' ? 'font-medium text-destructive' : 'text-muted-foreground',
            )}
          >
            {SAVE_STATUS_LABEL[queue.status]}
          </p>
          <Button
            type="button"
            size="sm"
            variant={markMode ? 'default' : 'outline'}
            aria-pressed={markMode}
            onClick={() => setMarkMode((on) => !on)}
          >
            Đánh dấu từ chưa hiểu
          </Button>
        </div>
        {queue.failures.length > 0 && (
          <ul
            role="alert"
            aria-label="Câu chưa lưu được"
            className="space-y-0.5 text-sm text-destructive"
          >
            {queue.failures.map((f) => (
              <li key={f.questionId}>
                Chưa lưu được câu {numberOf.get(f.questionId) ?? '?'} — {f.message}
              </li>
            ))}
          </ul>
        )}
        {markMode && (
          <p className="text-xs text-muted-foreground">
            Chạm vào từ bạn chưa hiểu để đánh dấu, chạm lại để bỏ. Việc đánh dấu không ảnh hưởng
            điểm. Tắt chế độ này để chọn đáp án.
          </p>
        )}
      </header>

      {attempt.paper.description && (
        <p className="whitespace-pre-wrap text-sm text-muted-foreground">
          {attempt.paper.description}
        </p>
      )}

      <QuestionRenderer
        paper={attempt.paper}
        value={answers}
        onChange={onChange}
        renderText={renderText}
        textInteractive={markMode}
        renderAudio={(group) => (
          <AttemptAudio
            attemptId={attempt.id}
            group={group}
            initialPlays={attempt.plays.find((p) => p.groupId === group.id)?.plays ?? 0}
            issueReported={attempt.audioIssueReported ?? false}
          />
        )}
      />

      {submitError && (
        <p role="alert" className="text-sm text-destructive">
          {submitError}
        </p>
      )}
      <div className="flex flex-wrap items-center justify-end gap-3">
        {unanswered > 0 && (
          <span className="text-sm text-muted-foreground">Còn {unanswered} câu chưa trả lời</span>
        )}
        <Button type="button" onClick={() => setConfirmOpen(true)} disabled={submitting}>
          {submitting ? 'Đang nộp…' : 'Nộp bài'}
        </Button>
      </div>

      <ConfirmDialog
        open={confirmOpen}
        title="Nộp bài?"
        description={
          <div className="space-y-1">
            <p>Sau khi nộp, bạn không sửa được câu trả lời.</p>
            {unanswered > 0 && <p>Bạn còn {unanswered} câu chưa trả lời.</p>}
            {queue.pendingCount > 0 && (
              <p className="font-medium text-destructive">
                Còn {queue.pendingCount} câu trả lời chưa lưu lên hệ thống. Hệ thống sẽ thử lưu lại
                trước khi nộp; nếu vẫn chưa lưu được, bài chưa được nộp.
              </p>
            )}
            {overLimit && <p>Có câu tự luận vượt giới hạn số từ. Bạn vẫn nộp được nếu muốn.</p>}
          </div>
        }
        confirmLabel="Xác nhận nộp"
        cancelLabel="Làm tiếp"
        busy={submitting}
        onCancel={() => setConfirmOpen(false)}
        onConfirm={() => {
          setConfirmOpen(false)
          void submit(false)
        }}
      />
    </div>
  )
}

/**
 * Trình phát của nhóm nghe khi làm bài: gọi `play` (đếm lượt) trước mỗi lần phát, khóa khi hết
 * lượt hoặc nhận 409 `PLAY_LIMIT_REACHED`. Tạm dừng rồi nghe tiếp không tính thêm lượt.
 * `preload="metadata"` (PERF-03); âm thanh tải qua fetch có xác thực (R-19).
 */
function AttemptAudio({
  attemptId,
  group,
  initialPlays,
  issueReported,
}: {
  attemptId: string
  group: PaperGroup
  initialPlays: number
  issueReported: boolean
}) {
  const showError = useApiErrorToast()
  const { url, error, loading } = useMediaObjectUrl(group.audioAssetId)
  const audioRef = useRef<HTMLAudioElement>(null)
  const [count, setCount] = useState<PlayResult>({ plays: initialPlays, maxPlays: group.maxPlays })
  const [locked, setLocked] = useState(false)
  const [playing, setPlaying] = useState(false)
  const [resumable, setResumable] = useState(false)
  const [reported, setReported] = useState(issueReported)

  const play = useMutation({
    mutationFn: () => recordPlay(attemptId, group.id),
    onSuccess: (result) => {
      setCount(result)
      const audio = audioRef.current
      if (!audio) return
      audio.currentTime = 0
      void audio.play()?.catch(() => {})
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'PLAY_LIMIT_REACHED') setLocked(true)
      else showError(err)
    },
  })

  const report = useMutation({
    mutationFn: () => reportAudioIssue(attemptId),
    onSuccess: () => setReported(true),
    onError: showError,
  })

  const max = count.maxPlays
  const exhausted = locked || (max != null && count.plays >= max)
  let label = 'Nghe'
  if (playing) label = 'Đang phát…'
  else if (resumable) label = 'Nghe tiếp'
  else if (exhausted) label = 'Đã nghe hết số lần'
  else if (max != null) label = `Nghe (còn ${max - count.plays} lần)`

  return (
    <div className="space-y-2">
      {loading && <p className="text-sm text-muted-foreground">Đang tải âm thanh…</p>}
      {error && <p className="text-sm text-destructive">Không tải được âm thanh. {error}</p>}
      {url && (
        <audio
          ref={audioRef}
          preload="metadata"
          src={url}
          aria-label="Âm thanh của phần nghe"
          onPlaying={() => {
            setPlaying(true)
            setResumable(false)
          }}
          onPause={(event) => {
            setPlaying(false)
            const audio = event.currentTarget
            setResumable(!audio.ended && audio.currentTime > 0)
          }}
          onEnded={() => {
            setPlaying(false)
            setResumable(false)
          }}
        />
      )}
      <div className="flex flex-wrap items-center gap-2">
        <Button
          type="button"
          size="sm"
          disabled={!url || play.isPending || playing || (exhausted && !resumable)}
          onClick={() => {
            if (resumable) void audioRef.current?.play()?.catch(() => {})
            else play.mutate()
          }}
        >
          {label}
        </Button>
        {playing && (
          <Button
            type="button"
            size="sm"
            variant="outline"
            onClick={() => audioRef.current?.pause()}
          >
            Tạm dừng
          </Button>
        )}
        {reported ? (
          <span className="text-sm text-muted-foreground">
            Đã báo lỗi âm thanh. Bạn vẫn trả lời và nộp bài bình thường.
          </span>
        ) : (
          <Button
            type="button"
            size="sm"
            variant="ghost"
            onClick={() => report.mutate()}
            disabled={report.isPending}
          >
            Báo lỗi âm thanh
          </Button>
        )}
      </div>
    </div>
  )
}
