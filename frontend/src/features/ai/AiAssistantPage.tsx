import { useState } from 'react'
import { Link } from 'react-router'
import { useMutation, useQuery } from '@tanstack/react-query'
import { BookOpen, Sparkles, Target } from 'lucide-react'
import {
  explainVocab,
  fetchAiStatus,
  generateAiLearningPlan,
  type AiLearningPlan,
  type VocabCard,
} from '@/lib/api/ai'
import { ApiError } from '@/lib/api/client'
import type { PlacementGoalType } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { useApiErrorToast } from '@/components/useApiErrorToast'
import { CEFR_TARGET_OPTIONS, GOAL_TYPE_OPTIONS } from '@/features/tests/shared/aimOptions'
import { AiPlanAndPackagesSection } from './AiPlanAndPackagesSection'

type Tab = 'plan' | 'vocab'

export default function AiAssistantPage() {
  const showError = useApiErrorToast()
  const [tab, setTab] = useState<Tab>('plan')

  // State tab lộ trình AI
  const [goalType, setGoalType] = useState<PlacementGoalType | ''>('')
  const [targetCefr, setTargetCefr] = useState('')
  const [weeklyHours, setWeeklyHours] = useState(4)
  const [goalNote, setGoalNote] = useState('')
  const [plan, setPlan] = useState<AiLearningPlan | null>(null)
  const [noPlacement, setNoPlacement] = useState(false)

  // State tab từ vựng
  const [word, setWord] = useState('')
  const [contextSentence, setContextSentence] = useState('')
  const [vocabCard, setVocabCard] = useState<VocabCard | null>(null)
  const [selectedAnswer, setSelectedAnswer] = useState<number | null>(null)

  const statusQuery = useQuery({
    queryKey: ['ai-status'],
    queryFn: fetchAiStatus,
    retry: false,
  })

  const planMutation = useMutation({
    mutationFn: () =>
      generateAiLearningPlan({
        goalType: goalType || undefined,
        targetCefr: targetCefr || undefined,
        weeklyHours: Number(weeklyHours) || 4,
        goalNote: goalNote.trim() || undefined,
      }),
    onSuccess: (res) => {
      setNoPlacement(false)
      setPlan(res)
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'NO_PLACEMENT_RESULT') {
        setNoPlacement(true)
        setPlan(null)
        return
      }
      showError(err)
    },
  })

  const vocabMutation = useMutation({
    mutationFn: () =>
      explainVocab({
        word: word.trim(),
        contextSentence: contextSentence.trim() || undefined,
      }),
    onSuccess: (res) => {
      setSelectedAnswer(null)
      setVocabCard(res)
    },
    onError: (err) => showError(err),
  })

  return (
    <div className="mx-auto max-w-4xl space-y-6 p-4 sm:p-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <h1 className="font-serif text-2xl font-semibold flex items-center gap-2">
            <Sparkles className="h-5 w-5 text-indigo-600" />
            Trợ lý học tập AI
          </h1>
          <p className="text-sm text-muted-foreground mt-1">
            Tạo lộ trình cá nhân hóa + gói học gợi ý từ kết quả test đầu vào và tra cứu/luyện tập từ
            vựng theo chuẩn CEFR-J.
          </p>
        </div>
        {statusQuery.data && (
          <span
            className={`inline-flex items-center rounded-full px-3 py-1 text-xs font-medium ${
              statusQuery.data.ollamaReachable
                ? 'bg-emerald-100 text-emerald-800'
                : 'bg-amber-100 text-amber-800'
            }`}
          >
            {statusQuery.data.ollamaReachable
              ? `AI Local sẵn sàng (${statusQuery.data.chatModel})`
              : `Chế độ dự phòng (${statusQuery.data.provider})`}
          </span>
        )}
      </div>

      {/* Tabs */}
      <div className="flex gap-2 border-b pb-2">
        <button
          type="button"
          onClick={() => setTab('plan')}
          className={`inline-flex items-center gap-1.5 rounded-lg px-3.5 py-2 text-sm font-medium transition-colors ${
            tab === 'plan'
              ? 'bg-indigo-600 text-white'
              : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
          }`}
        >
          <Target className="h-4 w-4" />
          Kế hoạch &amp; gói gợi ý từ test đầu vào
        </button>
        <button
          type="button"
          onClick={() => setTab('vocab')}
          className={`inline-flex items-center gap-1.5 rounded-lg px-3.5 py-2 text-sm font-medium transition-colors ${
            tab === 'vocab'
              ? 'bg-indigo-600 text-white'
              : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
          }`}
        >
          <BookOpen className="h-4 w-4" />
          Trợ lý từ vựng CEFR-J
        </button>
      </div>

      {tab === 'plan' ? (
        <div className="space-y-5">
          <Card className="p-5 space-y-4">
            <div className="grid gap-4 sm:grid-cols-4">
              <div>
                <label
                  htmlFor="ai-goal-type"
                  className="block text-xs font-semibold text-slate-700 mb-1"
                >
                  Nhóm mục tiêu (Aim)
                </label>
                <select
                  id="ai-goal-type"
                  value={goalType}
                  onChange={(e) => setGoalType(e.target.value as PlacementGoalType | '')}
                  className="flex h-10 w-full rounded-[var(--radius)] border border-input bg-white px-2.5 text-sm"
                >
                  <option value="">Tự lấy từ bài test</option>
                  {GOAL_TYPE_OPTIONS.map((g) => (
                    <option key={g.value} value={g.value}>
                      {g.label}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label
                  htmlFor="ai-target-cefr"
                  className="block text-xs font-semibold text-slate-700 mb-1"
                >
                  Mức CEFR đích
                </label>
                <select
                  id="ai-target-cefr"
                  value={targetCefr}
                  onChange={(e) => setTargetCefr(e.target.value)}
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
                  htmlFor="ai-weekly-hours"
                  className="block text-xs font-semibold text-slate-700 mb-1"
                >
                  Số giờ tự học / tuần
                </label>
                <Input
                  id="ai-weekly-hours"
                  type="number"
                  min={1}
                  max={30}
                  value={weeklyHours}
                  onChange={(e) => setWeeklyHours(Number(e.target.value))}
                />
              </div>
              <div>
                <label
                  htmlFor="ai-goal-note"
                  className="block text-xs font-semibold text-slate-700 mb-1"
                >
                  Mục tiêu cá nhân
                </label>
                <Input
                  id="ai-goal-note"
                  value={goalNote}
                  onChange={(e) => setGoalNote(e.target.value)}
                  placeholder="VD: IELTS 6.5"
                />
              </div>
            </div>
            <div className="flex justify-end">
              <Button
                type="button"
                onClick={() => planMutation.mutate()}
                disabled={planMutation.isPending}
              >
                {planMutation.isPending
                  ? 'Đang phân tích bài test…'
                  : 'Tạo kế hoạch từ test đầu vào'}
              </Button>
            </div>
          </Card>

          {noPlacement && (
            <Card className="p-5 border-amber-200 bg-amber-50 space-y-2">
              <p className="text-sm font-medium text-amber-900">
                Bạn chưa có kết quả bài test đầu vào nào.
              </p>
              <p className="text-xs text-amber-800">
                Hãy chọn mục tiêu và hoàn thành bài test thử trình độ để AI đọc trình độ CEFR, chủ
                đề yếu và vốn từ vựng hiện tại của bạn.
              </p>
              <Link
                to="/student/placement"
                className="inline-block text-xs font-semibold text-indigo-700 underline underline-offset-2"
              >
                Đi tới trang Test đầu vào
              </Link>
            </Card>
          )}

          {plan && <AiPlanAndPackagesSection plan={plan} />}
        </div>
      ) : (
        <div className="space-y-5">
          <Card className="p-5 space-y-4">
            <form
              onSubmit={(e) => {
                e.preventDefault()
                if (word.trim()) vocabMutation.mutate()
              }}
              className="space-y-3"
            >
              <div className="grid gap-3 sm:grid-cols-3">
                <div>
                  <label
                    htmlFor="ai-vocab-word"
                    className="block text-xs font-semibold text-slate-700 mb-1"
                  >
                    Từ tiếng Anh cần tra
                  </label>
                  <Input
                    id="ai-vocab-word"
                    value={word}
                    onChange={(e) => setWord(e.target.value)}
                    placeholder="Ví dụ: resilient"
                    required
                  />
                </div>
                <div className="sm:col-span-2">
                  <label
                    htmlFor="ai-vocab-context"
                    className="block text-xs font-semibold text-slate-700 mb-1"
                  >
                    Câu ngữ cảnh (tùy chọn)
                  </label>
                  <Input
                    id="ai-vocab-context"
                    value={contextSentence}
                    onChange={(e) => setContextSentence(e.target.value)}
                    placeholder="Ví dụ: Students need to stay resilient during exams."
                  />
                </div>
              </div>
              <div className="flex justify-end">
                <Button type="submit" disabled={vocabMutation.isPending || !word.trim()}>
                  {vocabMutation.isPending ? 'Đang phân tích…' : 'Phân tích từ vựng'}
                </Button>
              </div>
            </form>
          </Card>

          {vocabCard && (
            <Card className="p-5 space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-2 border-b pb-3">
                <div className="flex items-baseline gap-2.5">
                  <h2 className="text-xl font-bold text-slate-900">{vocabCard.word}</h2>
                  {vocabCard.ipa && <span className="text-sm text-slate-500">{vocabCard.ipa}</span>}
                  <span className="text-xs italic text-slate-500">{vocabCard.partOfSpeech}</span>
                </div>
                <span className="rounded-full bg-indigo-100 px-3 py-0.5 text-xs font-semibold text-indigo-800">
                  CEFR-J: {vocabCard.cefrLevel}
                </span>
              </div>

              <div className="space-y-1">
                <p className="text-base font-medium text-slate-900">{vocabCard.meaningVi}</p>
                {vocabCard.definitionEn && (
                  <p className="text-xs text-slate-600">{vocabCard.definitionEn}</p>
                )}
              </div>

              {vocabCard.examples.length > 0 && (
                <div className="space-y-1.5">
                  <p className="text-xs font-semibold text-slate-700">Ví dụ:</p>
                  <ul className="space-y-1.5 text-sm">
                    {vocabCard.examples.map((ex, i) => (
                      <li key={i} className="rounded-lg bg-slate-50 p-2.5">
                        <p className="font-medium text-slate-900">{ex.en}</p>
                        {ex.vi && <p className="text-xs text-slate-600 mt-0.5">{ex.vi}</p>}
                      </li>
                    ))}
                  </ul>
                </div>
              )}

              {vocabCard.collocations.length > 0 && (
                <div className="flex flex-wrap items-center gap-1.5">
                  <span className="text-xs font-semibold text-slate-700">Cụm từ hay dùng:</span>
                  {vocabCard.collocations.map((c) => (
                    <span
                      key={c}
                      className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs text-slate-700"
                    >
                      {c}
                    </span>
                  ))}
                </div>
              )}

              {vocabCard.studyTip && (
                <p className="text-xs text-indigo-700 bg-indigo-50 rounded-lg p-2.5">
                  Mẹo ghi nhớ: {vocabCard.studyTip}
                </p>
              )}

              {vocabCard.miniQuiz && (
                <div className="border-t pt-3 space-y-2">
                  <p className="text-xs font-semibold text-slate-800">
                    Kiểm tra nhanh: {vocabCard.miniQuiz.question}
                  </p>
                  <div className="grid gap-2 sm:grid-cols-2">
                    {vocabCard.miniQuiz.options.map((opt, idx) => {
                      const picked = selectedAnswer === idx
                      const isCorrect = idx === vocabCard.miniQuiz!.correctIndex
                      return (
                        <button
                          key={idx}
                          type="button"
                          onClick={() => setSelectedAnswer(idx)}
                          className={`rounded-lg border px-3 py-2 text-left text-xs transition-colors ${
                            selectedAnswer === null
                              ? 'border-slate-200 hover:bg-slate-50'
                              : isCorrect
                                ? 'border-emerald-500 bg-emerald-50 text-emerald-900 font-medium'
                                : picked
                                  ? 'border-red-400 bg-red-50 text-red-900'
                                  : 'border-slate-200 opacity-70'
                          }`}
                        >
                          {opt}
                        </button>
                      )
                    })}
                  </div>
                </div>
              )}
            </Card>
          )}
        </div>
      )}
    </div>
  )
}
