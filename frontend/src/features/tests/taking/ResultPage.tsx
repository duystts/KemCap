import { useEffect, useMemo, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { useMutation, useQuery } from '@tanstack/react-query'
import { Sparkles, Target } from 'lucide-react'
import { generateAiLearningPlan, type AiLearningPlan } from '@/lib/api/ai'
import { getAttempt, isAttemptOpen } from '@/lib/api/tests'
import type {
  AttemptResult,
  PlacementGoalType,
  UnknownWordsResult,
  VocabLevel,
  WordCefr,
} from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { errorMessage } from '@/components/useApiErrorToast'
import { AiPlanAndPackagesSection } from '@/features/ai/AiPlanAndPackagesSection'
import {
  CEFR_TARGET_OPTIONS,
  GOAL_TYPE_LABEL,
  GOAL_TYPE_OPTIONS,
  SELF_LEVEL_LABEL,
} from '../shared/aimOptions'
import { QuestionRenderer } from '../shared/QuestionRenderer'
import { answerValues } from '../shared/answerValues'
import {
  AnswerFooter,
  AnswersWithoutPaper,
  DiagnosisSection,
  ResultSummary,
} from '../shared/ResultSections'
import { markerRenderText, useUnknownWords } from '../shared/useUnknownWords'
import { tokenize } from '../shared/wordTokens'

const linkButton =
  'inline-flex h-10 items-center justify-center rounded-[var(--radius)] px-4 text-sm font-medium'

function formatDateTime(value: string): string {
  return new Date(value).toLocaleString('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  })
}

/**
 * Trang kết quả (FR-S17, FR-S20, FR-S31; S-US3.5, S-US3.12): bảng kỹ năng, mức tổng, phần chẩn
 * đoán, lộ trình AI + gợi ý gói học cho test đầu vào, bài làm của người làm kèm điểm/nhận xét;
 * đánh dấu thêm từ chưa hiểu sau khi nộp (FR-S30). Lượt PLACEMENT không bao giờ hiện đáp án đúng.
 */
export default function ResultPage() {
  const { id = '' } = useParams()
  const navigate = useNavigate()
  const query = useQuery({ queryKey: ['attempt', id, 'result'], queryFn: () => getAttempt(id) })
  const data = query.data
  const open = data && isAttemptOpen(data)

  useEffect(() => {
    if (open) navigate(`/student/attempts/${id}`, { replace: true })
  }, [open, id, navigate])

  if (query.isError) {
    return (
      <p role="alert" className="text-sm text-destructive">
        {errorMessage(query.error)}
      </p>
    )
  }
  if (!data || isAttemptOpen(data)) {
    return <p className="text-sm text-muted-foreground">Đang tải kết quả…</p>
  }
  return <ResultView attemptId={id} result={data} />
}

/** Từ đã đánh dấu theo câu; backend chưa trả map theo câu thì suy ra từ danh sách của chẩn đoán. */
function initialMarked(result: AttemptResult): Record<string, string[]> {
  if (result.unknownWords) return result.unknownWords
  const words = new Set(result.diagnosis?.unknownWords.map((w) => w.word) ?? [])
  if (!result.paper || words.size === 0) return {}
  const map: Record<string, string[]> = {}
  for (const group of result.paper.groups) {
    group.questions.forEach((q, i) => {
      const texts = [q.prompt, ...q.options.map((o) => o.text)]
      if (i === 0 && group.passage) texts.push(group.passage)
      const found = [
        ...new Set(
          texts.flatMap((t) => tokenize(t).flatMap((tok) => (tok.word ? [tok.word] : []))),
        ),
      ].filter((w) => words.has(w))
      if (found.length) map[q.id] = found
    })
  }
  return map
}

function ResultView({ attemptId, result }: { attemptId: string; result: AttemptResult }) {
  const isPlacement = result.source === 'PLACEMENT'
  const diagnosis = result.diagnosis ?? null
  const [vocabLevel, setVocabLevel] = useState<VocabLevel | null>(diagnosis?.vocabLevel ?? null)
  const [wordLevels, setWordLevels] = useState<Record<string, WordCefr>>(() =>
    Object.fromEntries((diagnosis?.unknownWords ?? []).map((w) => [w.word, w.cefr])),
  )
  const [initial] = useState(() => initialMarked(result))
  const marker = useUnknownWords(attemptId, initial, {
    onSaved: (_questionId: string, saved: UnknownWordsResult) => {
      setVocabLevel(saved.vocabLevel)
      setWordLevels((cur) => ({
        ...cur,
        ...Object.fromEntries(saved.words.map((w) => [w.word, w.cefr])),
      }))
    },
  })
  const markedWords = useMemo(
    () => [...new Set(Object.values(marker.marked).flat())].sort(),
    [marker.marked],
  )

  // State sinh lộ trình AI & gói gợi ý ngay tại trang kết quả test đầu vào
  const [aiGoalType, setAiGoalType] = useState<PlacementGoalType | ''>(result.aim?.goalType ?? '')
  const [aiTargetCefr, setAiTargetCefr] = useState<string>(result.aim?.targetCefr ?? '')
  const [aiGoalNote, setAiGoalNote] = useState<string>(result.aim?.targetLabel ?? '')
  const [aiWeeklyHours, setAiWeeklyHours] = useState<number>(result.aim?.weeklyHours ?? 4)
  const [aiPlan, setAiPlan] = useState<AiLearningPlan | null>(null)
  const [aiError, setAiError] = useState<string | null>(null)

  const planMutation = useMutation({
    mutationFn: () =>
      generateAiLearningPlan({
        attemptId,
        goalType: aiGoalType || undefined,
        targetCefr: aiTargetCefr || undefined,
        goalNote: aiGoalNote.trim() || undefined,
        weeklyHours: Number(aiWeeklyHours) || 4,
      }),
    onSuccess: (plan) => {
      setAiError(null)
      setAiPlan(plan)
    },
    onError: (err) => {
      setAiError(errorMessage(err))
    },
  })

  return (
    <div className="mx-auto w-full max-w-3xl space-y-6 pb-16">
      <header className="space-y-1">
        <p className="text-sm text-muted-foreground">
          {isPlacement ? 'Kết quả test thử trình độ' : 'Kết quả bài làm'}
        </p>
        <h1 className="font-serif text-2xl font-semibold">
          {result.testTitle ?? 'Kết quả bài làm'}
        </h1>
        <p className="text-sm text-muted-foreground">
          Nộp lúc {formatDateTime(result.submittedAt)}
          {result.late && <span className="ml-2 font-medium text-destructive">Nộp trễ</span>}
        </p>
      </header>

      {isPlacement && result.aim && (
        <div className="flex flex-wrap items-center gap-2 rounded-xl border border-indigo-200 bg-indigo-50/70 px-4 py-3 text-sm">
          <Target className="h-4 w-4 text-indigo-600 shrink-0" />
          <span className="font-medium text-indigo-950">Mục tiêu bạn đã chọn:</span>
          {result.aim.goalType && (
            <span className="rounded-full bg-white border border-indigo-200 px-2.5 py-0.5 text-xs font-medium text-indigo-800">
              {GOAL_TYPE_LABEL[result.aim.goalType] ?? result.aim.goalType}
            </span>
          )}
          {result.aim.targetLabel && (
            <span className="rounded-full bg-indigo-600 px-2.5 py-0.5 text-xs font-medium text-white">
              {result.aim.targetLabel}
            </span>
          )}
          {result.aim.targetCefr && (
            <span className="rounded-full bg-white border border-indigo-200 px-2.5 py-0.5 text-xs font-medium text-indigo-800">
              Đích CEFR: {result.aim.targetCefr}
            </span>
          )}
          {result.aim.selfLevel && (
            <span className="text-xs text-indigo-900">
              · Tự đánh giá: {SELF_LEVEL_LABEL[result.aim.selfLevel] ?? result.aim.selfLevel}
            </span>
          )}
          {result.aim.weeklyHours && (
            <span className="text-xs text-indigo-900">· {result.aim.weeklyHours} giờ/tuần</span>
          )}
        </div>
      )}

      {isPlacement && (
        <p className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm">
          Đây là kết quả sơ bộ, chưa phải kiểm tra đầu vào chính thức. Giáo viên sẽ kiểm tra lại
          trình độ của bạn khi bắt đầu học.
        </p>
      )}
      {result.status === 'AWAITING_GRADING' && (
        <p className="text-sm text-muted-foreground">
          Phần tự luận đang chờ chấm. Kết quả sẽ được cập nhật và bạn nhận được thông báo khi chấm
          xong.
        </p>
      )}

      <ResultSummary result={result} />

      {isPlacement && diagnosis && (
        <DiagnosisSection
          diagnosis={diagnosis}
          vocabLevel={vocabLevel}
          markedWords={markedWords}
          wordLevels={wordLevels}
        />
      )}

      {/* Sinh lộ trình AI & gợi ý gói học ngay sau test đầu vào */}
      {isPlacement && (
        <section aria-labelledby="result-ai-roadmap" className="space-y-4">
          <Card className="p-5 space-y-4 border-indigo-200 bg-gradient-to-br from-indigo-50/40 to-white">
            <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
              <div className="space-y-1">
                <div className="flex items-center gap-2">
                  <Sparkles className="h-4 w-4 text-indigo-600" />
                  <h2 id="result-ai-roadmap" className="font-serif text-lg font-semibold">
                    Lộ trình AI đạt mục tiêu &amp; gói học gợi ý
                  </h2>
                </div>
                <p className="text-xs text-muted-foreground">
                  Dựa trên trình độ CEFR, chủ đề yếu và từ vựng từ bài test này, trợ lý AI sẽ thiết
                  kế các chặng học cụ thể và đề xuất gói 1 kèm 1 phù hợp nhất.
                </p>
              </div>
              <Button
                type="button"
                onClick={() => planMutation.mutate()}
                disabled={planMutation.isPending}
                className="shrink-0"
              >
                {planMutation.isPending
                  ? 'AI đang xây dựng lộ trình…'
                  : aiPlan
                    ? 'Tạo lại lộ trình AI'
                    : 'Sinh lộ trình AI & gợi ý gói'}
              </Button>
            </div>

            <div className="grid gap-3 sm:grid-cols-4">
              <div>
                <label
                  htmlFor="result-ai-goal-type"
                  className="block text-[11px] font-semibold text-slate-700 mb-1"
                >
                  Nhóm mục tiêu
                </label>
                <select
                  id="result-ai-goal-type"
                  value={aiGoalType}
                  onChange={(e) => setAiGoalType(e.target.value as PlacementGoalType | '')}
                  className="flex h-10 w-full rounded-[var(--radius)] border border-input bg-white px-2.5 text-sm"
                >
                  <option value="">Theo bài test</option>
                  {GOAL_TYPE_OPTIONS.map((g) => (
                    <option key={g.value} value={g.value}>
                      {g.label}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label
                  htmlFor="result-ai-target-cefr"
                  className="block text-[11px] font-semibold text-slate-700 mb-1"
                >
                  Đích CEFR
                </label>
                <select
                  id="result-ai-target-cefr"
                  value={aiTargetCefr}
                  onChange={(e) => setAiTargetCefr(e.target.value)}
                  className="flex h-10 w-full rounded-[var(--radius)] border border-input bg-white px-2.5 text-sm"
                >
                  <option value="">Tự động</option>
                  {CEFR_TARGET_OPTIONS.map((c) => (
                    <option key={c} value={c}>
                      {c}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label
                  htmlFor="result-ai-hours"
                  className="block text-[11px] font-semibold text-slate-700 mb-1"
                >
                  Giờ học / tuần
                </label>
                <Input
                  id="result-ai-hours"
                  type="number"
                  min={1}
                  max={30}
                  value={aiWeeklyHours}
                  onChange={(e) => setAiWeeklyHours(Number(e.target.value))}
                />
              </div>
              <div>
                <label
                  htmlFor="result-ai-note"
                  className="block text-[11px] font-semibold text-slate-700 mb-1"
                >
                  Mục tiêu cụ thể
                </label>
                <Input
                  id="result-ai-note"
                  value={aiGoalNote}
                  onChange={(e) => setAiGoalNote(e.target.value)}
                  placeholder="VD: IELTS 6.5"
                />
              </div>
            </div>

            {aiError && (
              <p role="alert" className="text-sm text-destructive">
                {aiError}
              </p>
            )}
          </Card>

          {aiPlan && <AiPlanAndPackagesSection plan={aiPlan} />}
        </section>
      )}

      {isPlacement && (
        <div className="flex flex-wrap gap-2">
          <Link
            to="/student/consultation"
            className={`${linkButton} bg-primary text-primary-foreground hover:opacity-90`}
          >
            Yêu cầu tư vấn
          </Link>
          <Link
            to="/student/offerings"
            className={`${linkButton} border border-border bg-white hover:bg-muted`}
          >
            Xem gói mở bán
          </Link>
        </div>
      )}

      <section aria-labelledby="result-work" className="space-y-3">
        <h2 id="result-work" className="font-serif text-xl font-semibold">
          Bài làm của bạn
        </h2>
        {/* FR-S30: đánh dấu từ chưa hiểu sau khi nộp với mọi lượt, kể cả bài được giao (T253) */}
        {result.paper && (
          <p className="text-sm text-muted-foreground">
            Chạm vào từ bạn chưa hiểu để đánh dấu (chạm lại để bỏ).
            {isPlacement && ' Mức từ vựng ở phần chẩn đoán sẽ được tính lại.'}
          </p>
        )}
        {result.paper ? (
          <QuestionRenderer
            paper={result.paper}
            value={answerValues(result.answers)}
            readOnly
            renderAudio={() => (
              <p className="text-sm text-muted-foreground">
                Âm thanh không phát lại ở trang kết quả.
              </p>
            )}
            renderText={markerRenderText(marker, true)}
            textInteractive
            renderQuestionFooter={(question) => (
              <AnswerFooter
                question={question}
                answer={result.answers.find((a) => a.questionId === question.id)}
                revealAllowed={!isPlacement}
              />
            )}
          />
        ) : (
          <AnswersWithoutPaper answers={result.answers} />
        )}
      </section>
    </div>
  )
}
