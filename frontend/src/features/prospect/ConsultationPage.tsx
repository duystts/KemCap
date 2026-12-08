import { useQuery } from '@tanstack/react-query'
import { useAuth } from '@/app/AuthProvider'
import { listMyConsultations } from '@/lib/api/catalog'
import { errorMessage } from '@/components/useApiErrorToast'
import { ConsultationForm, ConsultationSummary } from './ConsultationForm'

/**
 * Yêu cầu tư vấn của học viên (S-US4.1, FR-S21): còn yêu cầu đang mở (Mới / Đã liên hệ) thì hiện
 * yêu cầu đó, ngược lại hiện form; bên dưới là các yêu cầu trước đây.
 */
export default function ConsultationPage() {
  const { me } = useAuth()
  const mine = useQuery({ queryKey: ['my-consultations'], queryFn: listMyConsultations })

  const open = mine.data?.find((r) => r.status !== 'CLOSED')
  const past = mine.data?.filter((r) => r !== open) ?? []

  return (
    <div className="mx-auto max-w-2xl space-y-6 p-4 sm:p-6">
      <div className="space-y-1">
        <h1 className="font-serif text-2xl font-semibold">Yêu cầu tư vấn</h1>
        <p className="text-sm text-muted-foreground">
          Để lại số điện thoại và khung giờ tiện liên hệ, giáo vụ sẽ gọi lại tư vấn lộ trình và gói
          học phù hợp với kết quả test của bạn.
        </p>
      </div>

      {mine.isError ? (
        <p role="alert" className="text-sm text-destructive">
          {errorMessage(mine.error)}
        </p>
      ) : !mine.data ? (
        <p className="text-sm text-muted-foreground">Đang tải…</p>
      ) : open ? (
        <section
          aria-labelledby="open-request-title"
          className="space-y-3 rounded-xl border border-border bg-white p-5"
        >
          <h2 id="open-request-title" className="font-serif text-lg font-semibold">
            Yêu cầu đang mở
          </h2>
          <p className="text-sm text-muted-foreground">
            Trung tâm đã nhận yêu cầu của bạn và sẽ liên hệ theo số điện thoại dưới đây.
          </p>
          <ConsultationSummary request={open} />
        </section>
      ) : (
        <ConsultationForm defaultPhone={me?.phone} />
      )}

      {past.length > 0 && (
        <section aria-labelledby="past-requests-title" className="space-y-3">
          <h2 id="past-requests-title" className="font-serif text-lg font-semibold">
            Yêu cầu trước đây
          </h2>
          <ul className="space-y-3">
            {past.map((r) => (
              <li key={r.id} className="rounded-xl border border-border bg-white p-4">
                <ConsultationSummary request={r} />
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  )
}
