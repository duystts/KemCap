import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { useMutation, useQuery } from '@tanstack/react-query'
import { CheckCircle2, Sparkles, Target } from 'lucide-react'
import { ApiError } from '@/lib/api/client'
import { getPlacement, startPlacementAttempt } from '@/lib/api/tests'
import type { PlacementGoalType, PlacementStartRequest, SelfAssessedLevel } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { errorMessage } from '@/components/useApiErrorToast'
import { CEFR_TARGET_OPTIONS, GOAL_TYPE_OPTIONS, SELF_LEVEL_OPTIONS } from '../shared/aimOptions'

const linkButton =
  'inline-flex h-10 items-center justify-center rounded-[var(--radius)] px-4 text-sm font-medium'
const primaryLink = `${linkButton} bg-primary text-primary-foreground hover:opacity-90`
const outlineLink = `${linkButton} border border-border bg-white hover:bg-muted`

function formatDate(value: string): string {
  return new Date(value).toLocaleDateString('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
  })
}

/**
 * Màn giới thiệu test thử trình độ (S-US3.1, S-US3.8): cho học viên chọn mục tiêu (Aim) & mức tự
 * đánh giá trước khi bắt đầu để hệ thống chọn đề phù hợp, lưu LearningGoal và phục vụ sinh lộ
 * trình AI + gói gợi ý ngay sau khi nộp bài.
 */
export default function PlacementPage() {
  const navigate = useNavigate()
  const [startError, setStartError] = useState<string | null>(null)

  // State mục tiêu (Aim) trước khi làm bài
  const [goalType, setGoalType] = useState<PlacementGoalType | undefined>(undefined)
  const [targetLabel, setTargetLabel] = useState('')
  const [targetCefr, setTargetCefr] = useState<string>('')
  const [selfLevel, setSelfLevel] = useState<SelfAssessedLevel | undefined>(undefined)
  const [weeklyHours, setWeeklyHours] = useState<number>(4)

  const info = useQuery({
    queryKey: ['placement', goalType ?? null, selfLevel ?? null],
    queryFn: () => (goalType || selfLevel ? getPlacement({ goalType, selfLevel }) : getPlacement()),
    placeholderData: (prev) => prev,
  })

  const start = useMutation({
    mutationFn: (payload?: PlacementStartRequest) => startPlacementAttempt(payload),
    onSuccess: (attempt) => navigate(`/student/attempts/${attempt.id}`),
    onError: (error) => {
      if (error instanceof ApiError && error.code === 'RETAKE_NOT_YET') {
        const next = error.details.nextAllowedAt
        setStartError(
          typeof next === 'string'
            ? `Bạn được làm lại từ ngày ${formatDate(next)}.`
            : errorMessage(error),
        )
        void info.refetch()
        return
      }
      setStartError(errorMessage(error))
    },
  })

  if (info.isError) {
    return (
      <p role="alert" className="text-sm text-destructive">
        {errorMessage(info.error)}
      </p>
    )
  }
  const data = info.data
  if (!data) return <p className="text-sm text-muted-foreground">Đang tải…</p>

  const lastResult = data.lastAttemptId && (
    <Link to={`/student/attempts/${data.lastAttemptId}/result`} className={outlineLink}>
      Xem kết quả gần nhất
    </Link>
  )
  const resume = data.inProgressAttemptId && (
    <Link to={`/student/attempts/${data.inProgressAttemptId}`} className={primaryLink}>
      Tiếp tục làm bài
    </Link>
  )

  if (!data.available) {
    // Bài công khai bị gỡ hoặc đổi khi còn lượt dở: lượt đó vẫn làm tiếp được (S-US3.1, FR-S15)
    if (resume || lastResult) {
      return (
        <div className="mx-auto max-w-2xl space-y-4">
          <h1 className="font-serif text-2xl font-semibold">Test thử trình độ</h1>
          <div className="space-y-3 rounded-xl border border-border bg-white p-5">
            <p>
              {resume
                ? 'Bạn còn một lượt làm bài dở. Bạn vẫn làm tiếp và nộp lượt này được.'
                : 'Hiện chưa mở bài test thử trình độ mới. Bạn vẫn xem được kết quả gần nhất.'}
            </p>
            <div className="flex flex-wrap gap-2">
              {resume}
              {lastResult}
            </div>
          </div>
        </div>
      )
    }
    return (
      <div className="mx-auto max-w-2xl space-y-4">
        <h1 className="font-serif text-2xl font-semibold">Test thử trình độ</h1>
        <div className="space-y-3 rounded-xl border border-border bg-white p-5">
          <p>Hiện chưa có bài test thử trình độ. Trung tâm sẽ mở bài test trong thời gian tới.</p>
          <p className="text-sm text-muted-foreground">
            Bạn có thể để lại số điện thoại để giáo vụ liên hệ tư vấn lộ trình học.
          </p>
          <Link to="/student/consultation" className={primaryLink}>
            Yêu cầu tư vấn
          </Link>
        </div>
      </div>
    )
  }

  const activeGoalOption = GOAL_TYPE_OPTIONS.find((g) => g.value === goalType)

  function handleSelectGoalType(next: PlacementGoalType) {
    if (goalType === next) {
      setGoalType(undefined)
      return
    }
    setGoalType(next)
    const opt = GOAL_TYPE_OPTIONS.find((g) => g.value === next)
    if (opt && opt.presets.length > 0 && !targetLabel.trim()) {
      setTargetLabel(opt.presets[1]?.label ?? opt.presets[0].label)
      setTargetCefr(opt.presets[1]?.targetCefr ?? opt.presets[0].targetCefr)
    }
  }

  function handleStart() {
    setStartError(null)
    const hasAim =
      goalType !== undefined ||
      selfLevel !== undefined ||
      targetLabel.trim().length > 0 ||
      targetCefr.length > 0
    if (!hasAim) {
      start.mutate(undefined)
      return
    }
    const payload: PlacementStartRequest = {
      goalType,
      selfLevel,
      targetCefr: targetCefr || undefined,
      targetLabel: targetLabel.trim() || undefined,
      weeklyHours: Number(weeklyHours) || 4,
    }
    start.mutate(payload)
  }

  return (
    <div className="mx-auto max-w-2xl space-y-5">
      <div className="space-y-1">
        <p className="text-sm text-muted-foreground">Test thử trình độ</p>
        <h1 className="font-serif text-2xl font-semibold">{data.testTitle}</h1>
      </div>

      {/* Bước 1: Hỏi mục tiêu (Aim) để điều chỉnh đề test & phục vụ lộ trình AI */}
      {!resume && data.canStart && (
        <section
          aria-labelledby="placement-aim-heading"
          className="space-y-4 rounded-xl border border-indigo-200 bg-gradient-to-br from-indigo-50/50 to-white p-5"
        >
          <div className="space-y-1">
            <div className="flex items-center gap-2">
              <Target className="h-4 w-4 text-indigo-600" />
              <h2 id="placement-aim-heading" className="font-serif text-lg font-semibold">
                Bước 1: Mục tiêu học tập của bạn (Aim)
              </h2>
            </div>
            <p className="text-xs text-muted-foreground">
              Chọn mục tiêu và ước lượng trình độ hiện tại để bài test được điều chỉnh phù hợp hơn.
              Sau khi nộp bài, AI sẽ sinh lộ trình đạt mục tiêu này và gợi ý gói học tương ứng.
            </p>
            {data.currentGoal && !goalType && (
              <p className="text-xs text-indigo-700">
                Mục tiêu đang lưu trong hồ sơ: <strong>{data.currentGoal.target}</strong> (bạn có
                thể giữ nguyên hoặc chọn mục tiêu mới bên dưới).
              </p>
            )}
          </div>

          {/* Nhóm mục tiêu */}
          <div className="space-y-2">
            <p className="text-xs font-semibold text-slate-700">Bạn học tiếng Anh để làm gì?</p>
            <div className="grid gap-2 sm:grid-cols-2" role="group" aria-label="Nhóm mục tiêu">
              {GOAL_TYPE_OPTIONS.map((opt) => {
                const active = goalType === opt.value
                return (
                  <button
                    key={opt.value}
                    type="button"
                    aria-pressed={active}
                    onClick={() => handleSelectGoalType(opt.value)}
                    className={`rounded-lg border px-3 py-2.5 text-left transition-colors ${
                      active
                        ? 'border-primary bg-indigo-50 ring-1 ring-primary'
                        : 'border-border bg-white hover:bg-slate-50'
                    }`}
                  >
                    <p className="text-sm font-medium text-slate-900">{opt.label}</p>
                    <p className="text-[11px] text-muted-foreground">{opt.description}</p>
                  </button>
                )
              })}
            </div>
          </div>

          {/* Đích đến cụ thể + CEFR */}
          {activeGoalOption && (
            <div className="space-y-2 rounded-lg border border-indigo-100 bg-white p-3.5">
              <p className="text-xs font-semibold text-slate-700">Mốc đích đến mong muốn</p>
              <div className="flex flex-wrap gap-1.5">
                {activeGoalOption.presets.map((preset) => {
                  const picked = targetLabel === preset.label
                  return (
                    <button
                      key={preset.label}
                      type="button"
                      onClick={() => {
                        setTargetLabel(preset.label)
                        setTargetCefr(preset.targetCefr)
                      }}
                      className={`rounded-full border px-2.5 py-1 text-xs font-medium transition-colors ${
                        picked
                          ? 'border-primary bg-primary text-primary-foreground'
                          : 'border-border bg-white text-slate-700 hover:bg-muted'
                      }`}
                    >
                      {preset.label}
                    </button>
                  )
                })}
              </div>
              <div className="grid gap-2.5 pt-1 sm:grid-cols-3">
                <div className="sm:col-span-2">
                  <label
                    htmlFor="aim-target-label"
                    className="block text-[11px] font-medium text-slate-600 mb-1"
                  >
                    Hoặc nhập mục tiêu cụ thể
                  </label>
                  <Input
                    id="aim-target-label"
                    value={targetLabel}
                    onChange={(e) => setTargetLabel(e.target.value)}
                    placeholder="Ví dụ: IELTS 6.5 trong 6 tháng"
                  />
                </div>
                <div>
                  <label
                    htmlFor="aim-target-cefr"
                    className="block text-[11px] font-medium text-slate-600 mb-1"
                  >
                    Mức CEFR đích
                  </label>
                  <select
                    id="aim-target-cefr"
                    value={targetCefr}
                    onChange={(e) => setTargetCefr(e.target.value)}
                    className="flex h-10 w-full rounded-[var(--radius)] border border-input bg-white px-3 text-sm"
                  >
                    <option value="">Tự động</option>
                    {CEFR_TARGET_OPTIONS.map((c) => (
                      <option key={c} value={c}>
                        {c}
                      </option>
                    ))}
                  </select>
                </div>
              </div>
            </div>
          )}

          {/* Mức tự đánh giá hiện tại */}
          <div className="space-y-2">
            <p className="text-xs font-semibold text-slate-700">
              Bạn tự đánh giá trình độ hiện tại ở mức nào?
            </p>
            <div className="flex flex-wrap gap-1.5" role="group" aria-label="Trình độ tự đánh giá">
              {SELF_LEVEL_OPTIONS.map((lvl) => {
                const active = selfLevel === lvl.value
                return (
                  <button
                    key={lvl.value}
                    type="button"
                    aria-pressed={active}
                    onClick={() => setSelfLevel(active ? undefined : lvl.value)}
                    title={lvl.hint}
                    className={`rounded-full border px-3 py-1.5 text-xs font-medium transition-colors ${
                      active
                        ? 'border-primary bg-primary text-primary-foreground'
                        : 'border-border bg-white text-slate-700 hover:bg-muted'
                    }`}
                  >
                    {lvl.label}
                  </button>
                )
              })}
            </div>
            {selfLevel && (
              <p className="text-[11px] text-muted-foreground">
                {SELF_LEVEL_OPTIONS.find((l) => l.value === selfLevel)?.hint}
              </p>
            )}
          </div>

          {/* Quỹ thời gian học mỗi tuần */}
          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-indigo-100 pt-3">
            <label htmlFor="aim-weekly-hours" className="text-xs font-medium text-slate-700">
              Thời gian bạn có thể học mỗi tuần (để AI tính tốc độ lộ trình):
            </label>
            <div className="flex items-center gap-2">
              <Input
                id="aim-weekly-hours"
                type="number"
                min={1}
                max={30}
                value={weeklyHours}
                onChange={(e) => setWeeklyHours(Number(e.target.value))}
                className="w-20"
              />
              <span className="text-xs text-muted-foreground">giờ/tuần</span>
            </div>
          </div>

          {(data.tailored || data.matchedAimTest) && (
            <div className="flex items-start gap-2 rounded-lg bg-emerald-50 border border-emerald-200 px-3 py-2 text-xs text-emerald-900">
              <CheckCircle2 className="mt-0.5 h-3.5 w-3.5 shrink-0 text-emerald-700" />
              <p>
                {data.matchedAimTest
                  ? `Đã chọn bài test chuyên biệt "${data.testTitle}" cho mục tiêu của bạn.`
                  : 'Đã tự động điều chỉnh độ khó câu hỏi phù hợp với mục tiêu & mức tự đánh giá của bạn.'}
                {data.tailored && data.totalQuestionCount && data.questionCount && (
                  <>
                    {' '}
                    ({data.questionCount}/{data.totalQuestionCount} câu trọng tâm
                    {data.durationMinutes ? `, ~${data.durationMinutes} phút` : ''}).
                  </>
                )}
              </p>
            </div>
          )}
        </section>
      )}

      <section className="space-y-3 rounded-xl border border-border bg-white p-5">
        {data.description && <p className="whitespace-pre-wrap text-sm">{data.description}</p>}
        <dl className="grid grid-cols-2 gap-3 text-sm">
          <div>
            <dt className="text-muted-foreground">Thời gian làm bài</dt>
            <dd className="font-medium">
              {data.durationMinutes ? `${data.durationMinutes} phút` : 'Không giới hạn'}
            </dd>
          </div>
          <div>
            <dt className="text-muted-foreground">Số câu</dt>
            <dd className="font-medium">
              {data.questionCount ?? '—'} câu
              {data.tailored &&
                data.totalQuestionCount &&
                data.totalQuestionCount !== data.questionCount && (
                  <span className="ml-1 text-xs font-normal text-indigo-700">
                    (lọc từ {data.totalQuestionCount} câu)
                  </span>
                )}
            </dd>
          </div>
        </dl>
        <ul className="list-disc space-y-1 pl-5 text-sm">
          <li>Đồng hồ chạy theo giờ của hệ thống và không dừng khi bạn đóng trang.</li>
          <li>Câu trả lời được lưu tự động; tải lại trang hay mất mạng ngắn vẫn không mất bài.</li>
          <li>Hết giờ, bài được nộp tự động với các câu đã trả lời.</li>
          <li>
            Phần nghe có thể giới hạn số lần nghe; nếu không phát được, hãy bấm báo lỗi âm thanh.
          </li>
          <li>Bạn có thể đánh dấu những từ chưa hiểu; việc này không ảnh hưởng điểm.</li>
        </ul>
        <p className="rounded-lg bg-amber-50 px-3 py-2 text-sm">
          Đây là kết quả sơ bộ để bạn tham khảo, chưa phải kiểm tra đầu vào chính thức với giáo
          viên.
        </p>
      </section>

      {startError && (
        <p role="alert" className="text-sm text-destructive">
          {startError}
        </p>
      )}

      <div className="flex flex-wrap items-center gap-2">
        {resume ? (
          resume
        ) : data.canStart ? (
          <Button type="button" onClick={handleStart} disabled={start.isPending}>
            {start.isPending ? 'Đang bắt đầu…' : 'Bắt đầu làm bài'}
          </Button>
        ) : (
          <p className="w-full text-sm">
            Bạn đã làm bài gần đây.{' '}
            {data.nextAllowedAt
              ? `Bạn được làm lại từ ngày ${formatDate(data.nextAllowedAt)}.`
              : 'Hiện chưa làm lại được.'}
          </p>
        )}
        {lastResult}
        {!resume && data.canStart && (
          <span className="inline-flex items-center gap-1 text-xs text-muted-foreground">
            <Sparkles className="h-3.5 w-3.5 text-indigo-500" />
            Có thể sinh lộ trình AI ngay sau khi nộp
          </span>
        )}
      </div>
    </div>
  )
}
