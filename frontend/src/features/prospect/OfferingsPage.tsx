import { useState } from 'react'
import { Link } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { createSelfEnrollment, listOfferings } from '@/lib/api/catalog'
import { ApiError } from '@/lib/api/client'
import type { EnrollmentDto, Offering } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { EmptyState } from '@/components/EmptyState'
import { errorMessage } from '@/components/useApiErrorToast'
import { PaymentInstructions } from './PaymentInstructions'

const formatVnd = (amount: number) => amount.toLocaleString('vi-VN') + ' đ'

const PENDING_EXISTS_MESSAGE =
  'Bạn đã có một gói đang chờ thanh toán. Hãy thanh toán hoặc hủy gói đó ở trang chào trước; muốn đăng ký thêm gói, vui lòng liên hệ giáo vụ.'

/**
 * Gói mở bán cho học viên tự đăng ký (S-US4.3, S-US4.4, FR-S22, FR-S24): khóa, số buổi, thời lượng,
 * thời hạn, học phí; xác nhận rồi tạo ghi danh "Chờ thanh toán" và hiện hướng dẫn thanh toán.
 */
export default function OfferingsPage() {
  const queryClient = useQueryClient()
  const offerings = useQuery({ queryKey: ['offerings'], queryFn: listOfferings })
  const [selectedMonths, setSelectedMonths] = useState<Record<string, number>>({})
  const [selected, setSelected] = useState<{ offering: Offering; months: number } | null>(null)
  const [created, setCreated] = useState<{
    enrollment: EnrollmentDto
    offering: Offering
    months: number
  } | null>(null)
  const [error, setError] = useState<string | null>(null)

  const getOptionFor = (o: Offering, months: number) => {
    if (months > 1) {
      const tier = o.discountTiers?.find((t) => t.months === months)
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
      sessions: o.sessions,
      validityDays: o.validityDays,
      listPriceVnd: o.priceVnd,
      discountPercent: 0,
      finalPriceVnd: o.priceVnd,
    }
  }

  const enroll = useMutation({
    mutationFn: ({ offering, months }: { offering: Offering; months: number }) =>
      createSelfEnrollment(offering.packageId, months),
    onSuccess: async (enrollment, { offering, months }) => {
      setSelected(null)
      setCreated({ enrollment, offering, months })
      await queryClient.invalidateQueries({ queryKey: ['student-status'] })
    },
    onError: (err) => {
      setSelected(null)
      setError(
        err instanceof ApiError && err.code === 'SELF_ENROLLMENT_PENDING_EXISTS'
          ? PENDING_EXISTS_MESSAGE
          : errorMessage(err),
      )
    },
  })

  if (created) {
    const enrolledPrice =
      created.enrollment.priceVnd ?? getOptionFor(created.offering, created.months).finalPriceVnd
    return (
      <div className="mx-auto max-w-2xl space-y-6 p-4 sm:p-6">
        <div className="space-y-1">
          <h1 className="font-serif text-2xl font-semibold">Đã đăng ký gói học</h1>
          <p className="text-sm text-muted-foreground">
            Gói <strong className="text-foreground">{created.offering.packageName}</strong>
            {created.months > 1 ? ` (${created.months} tháng)` : ''} đang chờ thanh toán. Học phí{' '}
            <strong className="text-foreground">{formatVnd(enrolledPrice)}</strong>. Giáo vụ sẽ phân
            công giáo viên (nếu bạn chưa có) và kích hoạt gói sau khi nhận thanh toán.
          </p>
        </div>
        <PaymentInstructions />
        <p className="text-sm text-muted-foreground">
          Bạn có thể xem lại hướng dẫn này hoặc hủy đăng ký khi chưa thanh toán ở{' '}
          <Link to="/student/packages" className="text-primary underline-offset-2 hover:underline">
            trang Gói học
          </Link>
          .
        </p>
      </div>
    )
  }

  return (
    <div className="mx-auto max-w-3xl space-y-6 p-4 sm:p-6">
      <div className="space-y-1">
        <h1 className="font-serif text-2xl font-semibold">Gói học đang mở đăng ký</h1>
        <p className="text-sm text-muted-foreground">
          Học 1 kèm 1 với giáo viên phụ trách. Sau khi đăng ký, bạn thanh toán theo hướng dẫn và
          giáo vụ kích hoạt gói.
        </p>
      </div>

      {error && (
        <div
          role="alert"
          className="space-y-1 rounded-lg border border-destructive/40 bg-white p-4 text-sm"
        >
          <p className="text-destructive">{error}</p>
          <Link
            to="/student/consultation"
            className="text-primary underline-offset-2 hover:underline"
          >
            Gửi yêu cầu tư vấn
          </Link>
        </div>
      )}

      {offerings.isError ? (
        <p role="alert" className="text-sm text-destructive">
          {errorMessage(offerings.error)}
        </p>
      ) : !offerings.data ? (
        <p className="text-sm text-muted-foreground">Đang tải…</p>
      ) : offerings.data.length === 0 ? (
        <EmptyState
          title="Chưa có gói nào mở đăng ký"
          description="Bạn có thể gửi yêu cầu tư vấn để trung tâm gọi lại."
        />
      ) : (
        <ul className="grid gap-4 sm:grid-cols-2" aria-label="Gói học mở đăng ký">
          {offerings.data.map((o) => {
            const activeMonths = selectedMonths[o.packageId] ?? 1
            const option = getOptionFor(o, activeMonths)
            const hasTiers = (o.discountTiers?.length ?? 0) > 0
            return (
              <li key={o.packageId}>
                <Card className="flex h-full flex-col gap-3">
                  <div className="space-y-1">
                    <p className="text-xs uppercase tracking-wide text-muted-foreground">
                      {o.courseName}
                    </p>
                    <h2 className="font-serif text-lg font-semibold">{o.packageName}</h2>
                  </div>

                  {hasTiers && (
                    <div className="space-y-1.5">
                      <p className="text-xs font-medium text-muted-foreground">Chọn kỳ hạn:</p>
                      <div className="flex flex-wrap gap-1.5">
                        <button
                          type="button"
                          onClick={() =>
                            setSelectedMonths((prev) => ({ ...prev, [o.packageId]: 1 }))
                          }
                          aria-pressed={activeMonths === 1}
                          className={`px-2.5 py-1 rounded-full text-xs font-medium border transition-colors ${
                            activeMonths === 1
                              ? 'border-primary bg-primary text-primary-foreground'
                              : 'border-border bg-background text-foreground hover:bg-muted'
                          }`}
                        >
                          1 tháng
                        </button>
                        {o.discountTiers!.map((tier) => (
                          <button
                            key={tier.months}
                            type="button"
                            onClick={() =>
                              setSelectedMonths((prev) => ({
                                ...prev,
                                [o.packageId]: tier.months,
                              }))
                            }
                            aria-pressed={activeMonths === tier.months}
                            className={`px-2.5 py-1 rounded-full text-xs font-medium border transition-colors ${
                              activeMonths === tier.months
                                ? 'border-primary bg-primary text-primary-foreground'
                                : 'border-border bg-background text-foreground hover:bg-muted'
                            }`}
                          >
                            {tier.months} tháng (-{tier.discountPercent}%)
                          </button>
                        ))}
                      </div>
                    </div>
                  )}

                  <dl className="grid grid-cols-2 gap-x-4 gap-y-1 text-sm">
                    <dt className="text-muted-foreground">Số buổi</dt>
                    <dd>{option.sessions} buổi</dd>
                    <dt className="text-muted-foreground">Mỗi buổi</dt>
                    <dd>{o.sessionMinutes} phút</dd>
                    <dt className="text-muted-foreground">Thời hạn</dt>
                    <dd>{option.validityDays} ngày</dd>
                    <dt className="text-muted-foreground">Học phí</dt>
                    <dd className="flex flex-wrap items-center gap-1.5">
                      {option.discountPercent > 0 && (
                        <>
                          <span className="text-xs line-through text-muted-foreground">
                            {formatVnd(option.listPriceVnd)}
                          </span>
                          <span className="rounded-full bg-emerald-100 px-1.5 py-0.5 text-[11px] font-semibold text-emerald-800">
                            -{option.discountPercent}%
                          </span>
                        </>
                      )}
                      <span className="font-semibold text-primary">
                        {formatVnd(option.finalPriceVnd)}
                      </span>
                    </dd>
                  </dl>
                  <div className="mt-auto pt-2">
                    <Button
                      className="w-full"
                      onClick={() => {
                        setError(null)
                        setSelected({ offering: o, months: activeMonths })
                      }}
                      aria-label={`Đăng ký ${o.packageName}`}
                    >
                      Đăng ký
                    </Button>
                  </div>
                </Card>
              </li>
            )
          })}
        </ul>
      )}

      <ConfirmDialog
        open={selected !== null}
        title="Xác nhận đăng ký gói học"
        description={
          selected &&
          (() => {
            const option = getOptionFor(selected.offering, selected.months)
            return (
              <span>
                Đăng ký <strong>{selected.offering.packageName}</strong>
                {selected.months > 1
                  ? ` (${selected.months} tháng, ${option.sessions} buổi)`
                  : ''}{' '}
                với học phí <strong>{formatVnd(option.finalPriceVnd)}</strong>
                {option.discountPercent > 0 ? ` (đã giảm ${option.discountPercent}%)` : ''}. Gói sẽ
                ở trạng thái &quot;Chờ thanh toán&quot; cho tới khi giáo vụ nhận thanh toán.
              </span>
            )
          })()
        }
        confirmLabel="Xác nhận đăng ký"
        busy={enroll.isPending}
        onConfirm={() => selected && enroll.mutate(selected)}
        onCancel={() => setSelected(null)}
      />
    </div>
  )
}
