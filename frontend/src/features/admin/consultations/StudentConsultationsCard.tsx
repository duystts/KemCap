import { useQuery } from '@tanstack/react-query'
import { listConsultations } from '@/lib/api/catalog'
import { fetchUser } from '@/lib/api/users'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { errorMessage } from '@/components/useApiErrorToast'
import { CONSULTATION_STATUS_LABEL } from '@/features/prospect/consultationLabels'

function HandlerName({ userId }: { userId: string }) {
  const user = useQuery({
    queryKey: ['user', userId],
    queryFn: () => fetchUser(userId),
    staleTime: 5 * 60_000,
  })
  return <>{user.data?.fullName ?? 'Giáo vụ'}</>
}

const formatTime = (iso: string) => new Date(iso).toLocaleString('vi-VN')

/**
 * Yêu cầu tư vấn của một học viên trên hồ sơ phía giáo vụ (S-US1.9 AC3, review U7 F3): trạng thái,
 * số điện thoại, ghi chú, người và thời điểm xử lý. Xử lý yêu cầu ở trang "Yêu cầu tư vấn".
 */
export default function StudentConsultationsCard({ studentId }: { studentId: string }) {
  const requests = useQuery({
    queryKey: ['consultations', 'student', studentId],
    queryFn: () => listConsultations(undefined, studentId),
  })

  return (
    <Card className="md:col-span-2">
      <CardHeader className="pb-3">
        <CardTitle className="text-base font-bold text-slate-800">Yêu cầu tư vấn</CardTitle>
      </CardHeader>
      <CardContent>
        {requests.isError ? (
          <p role="alert" className="text-sm text-destructive">
            {errorMessage(requests.error)}
          </p>
        ) : !requests.data ? (
          <p className="text-sm text-muted-foreground">Đang tải…</p>
        ) : requests.data.length === 0 ? (
          <p className="text-xs text-slate-400 italic">Học viên chưa gửi yêu cầu tư vấn nào.</p>
        ) : (
          <ul className="divide-y" aria-label="Yêu cầu tư vấn của học viên">
            {[...requests.data].reverse().map((r) => (
              <li key={r.id} className="space-y-1 py-3 text-sm">
                <div className="flex flex-wrap items-baseline justify-between gap-2">
                  <span className="font-semibold">{CONSULTATION_STATUS_LABEL[r.status]}</span>
                  <span className="text-xs text-muted-foreground">
                    Gửi {formatTime(r.createdAt)}
                  </span>
                </div>
                <dl className="grid gap-x-4 gap-y-1 sm:grid-cols-[auto_1fr]">
                  <dt className="text-muted-foreground">Số điện thoại</dt>
                  <dd>{r.phone ?? '—'}</dd>
                  <dt className="text-muted-foreground">Khung giờ</dt>
                  <dd>{r.preferredTime ?? '—'}</dd>
                  <dt className="text-muted-foreground">Ghi chú</dt>
                  <dd className="whitespace-pre-line">{r.note ?? '—'}</dd>
                  {r.handledAt && (
                    <>
                      <dt className="text-muted-foreground">Xử lý</dt>
                      <dd>
                        {r.handledBy ? <HandlerName userId={r.handledBy} /> : 'Hệ thống'},{' '}
                        {formatTime(r.handledAt)}
                      </dd>
                    </>
                  )}
                  {r.handlerNote && (
                    <>
                      <dt className="text-muted-foreground">Ghi chú xử lý</dt>
                      <dd className="whitespace-pre-line">{r.handlerNote}</dd>
                    </>
                  )}
                </dl>
              </li>
            ))}
          </ul>
        )}
      </CardContent>
    </Card>
  )
}
