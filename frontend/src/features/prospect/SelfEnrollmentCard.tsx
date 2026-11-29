import { useQuery } from '@tanstack/react-query'
import { fetchEnrollment, getStudentStatus } from '@/lib/api/catalog'
import { SelfEnrollmentActions } from './SelfEnrollmentActions'

const formatVnd = (amount: number) => amount.toLocaleString('vi-VN') + ' đ'

/**
 * Thẻ ghi danh tự đăng ký đang chờ thanh toán ở trang chào (S-US4.5 #2, S-US4.7): tên gói, học
 * phí, hướng dẫn thanh toán và nút hủy có xác nhận. Không có ghi danh chờ thì không hiện gì. Tên gói
 * lấy từ `student-status` nên vẫn đúng khi gói đã thôi mở bán (review U7 F11).
 */
export function SelfEnrollmentCard() {
  const status = useQuery({ queryKey: ['student-status'], queryFn: getStudentStatus })
  const pendingId = status.data?.pendingSelfEnrollmentId ?? null

  const enrollment = useQuery({
    queryKey: ['enrollment', pendingId],
    queryFn: () => fetchEnrollment(pendingId as string),
    enabled: pendingId !== null,
  })

  if (!pendingId) return null

  const packageName = status.data?.pendingPackageName ?? 'Gói học tự đăng ký'
  const price = enrollment.data?.priceVnd

  return (
    <section
      aria-labelledby="pending-enrollment-title"
      className="space-y-4 rounded-xl border border-primary/40 bg-white p-5 shadow-sm"
    >
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h2 id="pending-enrollment-title" className="font-serif text-lg font-semibold">
          {packageName}
        </h2>
        <span className="rounded-full bg-amber-100 px-2.5 py-0.5 text-xs font-medium text-amber-800">
          Chờ thanh toán
        </span>
      </div>
      {price != null && (
        <p className="text-sm">
          Học phí: <strong>{formatVnd(price)}</strong>
        </p>
      )}
      <SelfEnrollmentActions enrollmentId={pendingId} packageName={packageName} />
    </section>
  )
}
