import { useState } from 'react'
import { Link } from 'react-router'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { CheckCircle2, Package, Sparkles } from 'lucide-react'
import type { AiLearningPlan, RecommendedPackage } from '@/lib/api/ai'
import { createSelfEnrollment } from '@/lib/api/catalog'
import { ApiError } from '@/lib/api/client'
import type { EnrollmentDto } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { errorMessage } from '@/components/useApiErrorToast'
import { PaymentInstructions } from '@/features/prospect/PaymentInstructions'
import { GOAL_TYPE_LABEL } from '@/features/tests/shared/aimOptions'

const formatVnd = (amount: number) => amount.toLocaleString('vi-VN') + ' đ'

const PENDING_EXISTS_MESSAGE =
  'Bạn đã có một gói đang chờ thanh toán. Hãy thanh toán hoặc hủy gói đó ở trang Gói học trước; muốn đăng ký thêm gói, vui lòng liên hệ giáo vụ.'

interface Props {
  plan: AiLearningPlan
  allowDirectEnroll?: boolean
}

function optionForMonths(pkg: RecommendedPackage, months: number) {
  if (months > 1) {
    const tier = pkg.discountTiers.find((t) => t.months === months)
    if (tier) {
      return {
        months: tier.months,
        sessions: tier.sessions,
        validityDays: tier.validityDays,
        listPriceVnd: tier.listPriceVnd,
        discountPercent: tier.discountPercent,
        finalPriceVnd: tier.finalPriceVnd,
      }
    }
  }
  return {
    months: 1,
    sessions: pkg.sessions,
    validityDays: pkg.validityDays,
    listPriceVnd: pkg.priceVnd,
    discountPercent: 0,
    finalPriceVnd: pkg.priceVnd,
  }
}

/**
 * Hiển thị lộ trình AI (chặng học + mẹo) kèm danh sách gói học gợi ý và đăng ký trực tiếp.
 * Dùng chung ở trang Kết quả test đầu vào (`ResultPage`) và trang Trợ lý AI (`AiAssistantPage`).
 */
export function AiPlanAndPackagesSection({ plan, allowDirectEnroll = true }: Props) {
  const queryClient = useQueryClient()
  const [selectedMonths, setSelectedMonths] = useState<Record<string, number>>({})
  const [confirmTarget, setConfirmTarget] = useState<{
    pkg: RecommendedPackage
    months: number
  } | null>(null)
  const [enrolled, setEnrolled] = useState<{
    enrollment: EnrollmentDto
    pkg: RecommendedPackage
    months: number
  } | null>(null)
  const [enrollError, setEnrollError] = useState<string | null>(null)

  const enrollMutation = useMutation({
    mutationFn: ({ pkg, months }: { pkg: RecommendedPackage; months: number }) =>
      createSelfEnrollment(pkg.packageId, months),
    onSuccess: async (enrollment, { pkg, months }) => {
      setConfirmTarget(null)
      setEnrollError(null)
      setEnrolled({ enrollment, pkg, months })
      await queryClient.invalidateQueries({ queryKey: ['student-status'] })
    },
    onError: (err) => {
      setConfirmTarget(null)
      setEnrollError(
        err instanceof ApiError && err.code === 'SELF_ENROLLMENT_PENDING_EXISTS'
          ? PENDING_EXISTS_MESSAGE
          : errorMessage(err),
      )
    },
  })

  const packages = plan.recommendedPackages ?? []

  return (
    <div className="space-y-5">
      {/* Tóm tắt lộ trình */}
      <Card className="p-5 space-y-2.5 border-indigo-200/80 bg-gradient-to-br from-indigo-50/50 to-white">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex flex-wrap items-center gap-2">
            <Sparkles className="h-4 w-4 text-indigo-600" />
            <h3 className="text-lg font-semibold text-slate-900">
              Lộ trình đề xuất: {plan.currentCefr} → {plan.targetCefr}
            </h3>
            {plan.goalType && (
              <span className="rounded-full bg-indigo-100 px-2.5 py-0.5 text-xs font-medium text-indigo-800">
                {GOAL_TYPE_LABEL[plan.goalType] ?? plan.goalType}
              </span>
            )}
            {plan.targetLabel && (
              <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700">
                {plan.targetLabel}
              </span>
            )}
          </div>
          <span className="rounded-full bg-white border border-indigo-200 px-2.5 py-0.5 text-xs font-medium text-indigo-700">
            {plan.weeklyHours} giờ/tuần · {plan.fallbackUsed ? 'Bản chuẩn' : plan.model}
          </span>
        </div>
        <p className="text-sm text-slate-700">{plan.summary}</p>
        {plan.preliminary && (
          <p className="text-xs text-amber-800 bg-amber-50 border border-amber-200 rounded-lg px-3 py-1.5">
            Lộ trình đang tính trên kết quả sơ bộ (phần tự luận chờ chấm). Bạn có thể tạo lại sau
            khi giáo viên chấm xong để tinh chỉnh thêm.
          </p>
        )}
      </Card>

      {/* Các chặng học */}
      <div className="grid gap-4 md:grid-cols-2">
        {plan.milestones.map((m, idx) => (
          <Card key={idx} className="p-4 space-y-2.5">
            <div className="flex items-start justify-between gap-2">
              <h4 className="font-semibold text-sm text-slate-900">{m.title}</h4>
              <span className="shrink-0 rounded bg-slate-100 px-2 py-0.5 text-[11px] font-medium text-slate-600">
                {m.duration}
              </span>
            </div>
            {m.focusSkills.length > 0 && (
              <div className="flex flex-wrap gap-1">
                {m.focusSkills.map((sk) => (
                  <span
                    key={sk}
                    className="rounded-full bg-emerald-50 px-2 py-0.5 text-[11px] text-emerald-700"
                  >
                    {sk}
                  </span>
                ))}
              </div>
            )}
            <ul className="list-disc pl-4 text-xs text-slate-700 space-y-1">
              {m.activities.map((a, i) => (
                <li key={i}>{a}</li>
              ))}
            </ul>
            {m.vocabFocus.length > 0 && (
              <p className="text-xs text-indigo-700">
                Từ vựng trọng tâm: <strong>{m.vocabFocus.join(', ')}</strong>
              </p>
            )}
          </Card>
        ))}
      </div>

      {/* Mẹo học tập */}
      {plan.studyTips.length > 0 && (
        <Card className="p-4 bg-slate-50 space-y-1.5">
          <p className="text-xs font-semibold text-slate-800">Mẹo học tập để đạt mục tiêu</p>
          <ul className="list-disc pl-4 text-xs text-slate-700 space-y-1">
            {plan.studyTips.map((t, i) => (
              <li key={i}>{t}</li>
            ))}
          </ul>
        </Card>
      )}

      {/* Gói học gợi ý */}
      {packages.length > 0 && (
        <section aria-labelledby="ai-recommended-packages" className="space-y-3 pt-1">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <Package className="h-4 w-4 text-indigo-600" />
              <h3 id="ai-recommended-packages" className="font-serif text-lg font-semibold">
                Gói học gợi ý phù hợp với lộ trình
              </h3>
            </div>
            <Link
              to="/student/offerings"
              className="text-xs font-medium text-primary underline-offset-2 hover:underline"
            >
              Xem tất cả gói mở bán →
            </Link>
          </div>

          {enrollError && (
            <div
              role="alert"
              className="rounded-lg border border-destructive/40 bg-white p-3 text-sm text-destructive"
            >
              {enrollError}
            </div>
          )}

          {enrolled && (
            <Card className="p-4 space-y-3 border-emerald-200 bg-emerald-50/50">
              <div className="flex items-start gap-2">
                <CheckCircle2 className="h-5 w-5 text-emerald-600 shrink-0 mt-0.5" />
                <div className="space-y-1 text-sm">
                  <p className="font-semibold text-emerald-950">
                    Đã đăng ký gói {enrolled.pkg.packageName}
                    {enrolled.months > 1 ? ` (${enrolled.months} tháng)` : ''}!
                  </p>
                  <p className="text-emerald-900">
                    Học phí:{' '}
                    <strong>
                      {formatVnd(
                        enrolled.enrollment.priceVnd ??
                          optionForMonths(enrolled.pkg, enrolled.months).finalPriceVnd,
                      )}
                    </strong>
                    . Bạn thanh toán theo hướng dẫn bên dưới để giáo vụ phân công giáo viên và kích
                    hoạt gói.
                  </p>
                </div>
              </div>
              <PaymentInstructions />
              <p className="text-xs text-muted-foreground">
                Theo dõi trạng thái hoặc hủy đăng ký khi chưa thanh toán tại{' '}
                <Link to="/student/packages" className="text-primary underline">
                  trang Gói học
                </Link>
                .
              </p>
            </Card>
          )}

          <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3" aria-label="Gói học AI gợi ý">
            {packages.map((pkg, idx) => {
              const activeMonths = selectedMonths[pkg.packageId] ?? pkg.recommendedMonths
              const opt = optionForMonths(pkg, activeMonths)
              const hasTiers = pkg.discountTiers.length > 0
              const isTop = idx === 0

              return (
                <li key={pkg.packageId}>
                  <Card
                    className={`flex h-full flex-col gap-3 p-4 ${
                      isTop ? 'border-indigo-400 ring-1 ring-indigo-200' : ''
                    }`}
                  >
                    <div className="space-y-1.5">
                      <div className="flex flex-wrap items-center justify-between gap-1">
                        <span
                          className={`rounded-full px-2 py-0.5 text-[11px] font-semibold ${
                            isTop ? 'bg-indigo-600 text-white' : 'bg-indigo-50 text-indigo-700'
                          }`}
                        >
                          {pkg.fitBadge}
                        </span>
                        <span className="text-[11px] font-medium text-emerald-700">
                          Phù hợp {pkg.matchScore}%
                        </span>
                      </div>
                      <p className="text-[11px] uppercase tracking-wide text-muted-foreground">
                        {pkg.courseName}
                      </p>
                      <h4 className="font-serif text-base font-semibold leading-snug">
                        {pkg.packageName}
                      </h4>
                    </div>

                    <p className="text-xs text-slate-600 leading-relaxed">{pkg.reason}</p>

                    {hasTiers && (
                      <div className="space-y-1">
                        <p className="text-[11px] font-medium text-muted-foreground">Kỳ hạn:</p>
                        <div className="flex flex-wrap gap-1">
                          <button
                            type="button"
                            onClick={() =>
                              setSelectedMonths((prev) => ({ ...prev, [pkg.packageId]: 1 }))
                            }
                            aria-pressed={activeMonths === 1}
                            className={`px-2 py-0.5 rounded-full text-[11px] font-medium border transition-colors ${
                              activeMonths === 1
                                ? 'border-primary bg-primary text-primary-foreground'
                                : 'border-border bg-white text-foreground hover:bg-muted'
                            }`}
                          >
                            1 tháng
                          </button>
                          {pkg.discountTiers.map((tier) => (
                            <button
                              key={tier.months}
                              type="button"
                              onClick={() =>
                                setSelectedMonths((prev) => ({
                                  ...prev,
                                  [pkg.packageId]: tier.months,
                                }))
                              }
                              aria-pressed={activeMonths === tier.months}
                              className={`px-2 py-0.5 rounded-full text-[11px] font-medium border transition-colors ${
                                activeMonths === tier.months
                                  ? 'border-primary bg-primary text-primary-foreground'
                                  : 'border-border bg-white text-foreground hover:bg-muted'
                              }`}
                            >
                              {tier.months} tháng (-{tier.discountPercent}%)
                            </button>
                          ))}
                        </div>
                      </div>
                    )}

                    <dl className="grid grid-cols-2 gap-x-2 gap-y-1 text-xs border-t pt-2.5">
                      <dt className="text-muted-foreground">Số buổi</dt>
                      <dd className="font-medium text-right">
                        {opt.sessions} buổi ({pkg.sessionMinutes}p)
                      </dd>
                      <dt className="text-muted-foreground">Thời hạn</dt>
                      <dd className="text-right">{opt.validityDays} ngày</dd>
                      <dt className="text-muted-foreground">Học phí</dt>
                      <dd className="text-right">
                        {opt.discountPercent > 0 && (
                          <span className="block text-[11px] line-through text-muted-foreground">
                            {formatVnd(opt.listPriceVnd)}
                          </span>
                        )}
                        <span className="font-semibold text-primary">
                          {formatVnd(opt.finalPriceVnd)}
                        </span>
                      </dd>
                    </dl>

                    {allowDirectEnroll && (
                      <div className="mt-auto pt-1">
                        <Button
                          type="button"
                          size="sm"
                          variant={isTop ? 'default' : 'outline'}
                          className="w-full"
                          onClick={() => {
                            setEnrollError(null)
                            setConfirmTarget({ pkg, months: activeMonths })
                          }}
                        >
                          Đăng ký gói này
                        </Button>
                      </div>
                    )}
                  </Card>
                </li>
              )
            })}
          </ul>
        </section>
      )}

      <ConfirmDialog
        open={confirmTarget !== null}
        title="Xác nhận đăng ký gói học gợi ý"
        description={
          confirmTarget &&
          (() => {
            const opt = optionForMonths(confirmTarget.pkg, confirmTarget.months)
            return (
              <span>
                Đăng ký <strong>{confirmTarget.pkg.packageName}</strong>
                {confirmTarget.months > 1
                  ? ` (${confirmTarget.months} tháng, ${opt.sessions} buổi)`
                  : ''}{' '}
                với học phí <strong>{formatVnd(opt.finalPriceVnd)}</strong>
                {opt.discountPercent > 0 ? ` (đã giảm ${opt.discountPercent}%)` : ''}. Gói sẽ ở
                trạng thái &quot;Chờ thanh toán&quot; cho tới khi giáo vụ nhận thanh toán.
              </span>
            )
          })()
        }
        confirmLabel="Xác nhận đăng ký"
        busy={enrollMutation.isPending}
        onConfirm={() => confirmTarget && enrollMutation.mutate(confirmTarget)}
        onCancel={() => setConfirmTarget(null)}
      />
    </div>
  )
}
