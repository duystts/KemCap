import { useState } from 'react'
import { Link } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { listConsultations, updateConsultation } from '@/lib/api/catalog'
import { getProficiency } from '@/lib/api/tests'
import type { ConsultationRequest, ConsultationStatus } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { EmptyState } from '@/components/EmptyState'
import { errorMessage, useApiErrorToast } from '@/components/useApiErrorToast'
import { CONSULTATION_STATUS_LABEL } from '@/features/prospect/consultationLabels'
import { cefrLabel, SKILL_LABEL } from '@/features/tests/shared/labels'

const FILTERS: ConsultationStatus[] = ['NEW', 'CONTACTED', 'CLOSED']

/**
 * Kết quả test thử gần nhất của người gửi, lấy qua `GET /students/{id}/proficiency` (khối
 * `preliminary`) để catalog không phải gọi learning (events-and-ports.md).
 */
function PlacementResult({ studentId }: { studentId: string }) {
  const query = useQuery({
    queryKey: ['proficiency', studentId],
    queryFn: () => getProficiency(studentId),
    staleTime: 60_000,
  })
  if (query.isPending) return <span className="text-muted-foreground">Đang tải…</span>
  if (query.isError) return <span className="text-muted-foreground">Không tải được</span>
  const preliminary = query.data.preliminary
  if (!preliminary) return <span className="text-muted-foreground">Chưa làm test thử</span>
  return (
    <span>
      {preliminary.skills
        .map((s) => `${SKILL_LABEL[s.skill]} ${s.pending ? 'chờ chấm' : cefrLabel(s.cefr)}`)
        .join(' · ')}
      {preliminary.weakTopics && preliminary.weakTopics.length > 0 && (
        <span className="block text-xs text-muted-foreground">
          Chủ đề yếu: {preliminary.weakTopics.map((t) => t.name).join(', ')}
        </span>
      )}
    </span>
  )
}

function RequestRow({ request }: { request: ConsultationRequest }) {
  const queryClient = useQueryClient()
  const showError = useApiErrorToast()
  const [note, setNote] = useState('')

  const update = useMutation({
    mutationFn: (status: 'CONTACTED' | 'CLOSED') =>
      updateConsultation(request.id, {
        status,
        handlerNote: request.studentAnonymized ? undefined : note.trim() || undefined,
      }),
    onSuccess: async (_data, status) => {
      setNote('')
      toast.success(status === 'CONTACTED' ? 'Đã đánh dấu "Đã liên hệ"' : 'Đã đóng yêu cầu tư vấn')
      await queryClient.invalidateQueries({ queryKey: ['consultations'] })
    },
    onError: (err) => showError(err),
  })

  const name = request.studentName ?? 'Học viên'
  return (
    <li className="space-y-3 rounded-xl border border-border bg-white p-5 shadow-sm">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h3 className="font-serif text-base font-semibold">
          <Link
            to={`/admin/students/${request.studentId}`}
            className="underline-offset-2 hover:underline"
          >
            {name}
          </Link>
        </h3>
        <span className="text-xs text-muted-foreground">
          Gửi {new Date(request.createdAt).toLocaleString('vi-VN')}
        </span>
      </div>
      <dl className="grid gap-x-4 gap-y-1 text-sm sm:grid-cols-[auto_1fr]">
        <dt className="text-muted-foreground">Email</dt>
        <dd>{request.studentEmail ?? '—'}</dd>
        <dt className="text-muted-foreground">Số điện thoại</dt>
        <dd>{request.phone ?? '—'}</dd>
        <dt className="text-muted-foreground">Khung giờ</dt>
        <dd>{request.preferredTime ?? '—'}</dd>
        <dt className="text-muted-foreground">Ghi chú</dt>
        <dd className="whitespace-pre-line">{request.note ?? '—'}</dd>
        <dt className="text-muted-foreground">Kết quả test</dt>
        <dd>
          <PlacementResult studentId={request.studentId} />
        </dd>
        {request.handledAt && (
          <>
            <dt className="text-muted-foreground">Xử lý lúc</dt>
            <dd>{new Date(request.handledAt).toLocaleString('vi-VN')}</dd>
          </>
        )}
        {request.handlerNote && (
          <>
            <dt className="text-muted-foreground">Ghi chú xử lý</dt>
            <dd className="whitespace-pre-line">{request.handlerNote}</dd>
          </>
        )}
      </dl>
      {request.status !== 'CLOSED' && (
        <div className="space-y-2 border-t border-border pt-3">
          {request.studentAnonymized ? (
            <p className="text-sm text-muted-foreground">Học viên đã ẩn danh, không lưu ghi chú.</p>
          ) : (
            <>
              <label htmlFor={`note-${request.id}`} className="block text-sm font-medium">
                Ghi chú xử lý cho {name}
              </label>
              <textarea
                id={`note-${request.id}`}
                rows={2}
                maxLength={1000}
                className="w-full rounded-md border border-border bg-white px-3 py-2 text-sm focus:outline-hidden focus:ring-2 focus:ring-primary/40"
                value={note}
                onChange={(e) => setNote(e.target.value)}
              />
              <p className="text-xs text-muted-foreground">
                Ghi chú được nối thêm vào ghi chú cũ, kèm thời điểm ghi.
              </p>
            </>
          )}
          <div className="flex flex-wrap gap-2">
            {request.status === 'NEW' && (
              <Button
                size="sm"
                disabled={update.isPending}
                onClick={() => update.mutate('CONTACTED')}
                aria-label={`Đánh dấu đã liên hệ ${name}`}
              >
                Đã liên hệ
              </Button>
            )}
            <Button
              size="sm"
              variant="outline"
              disabled={update.isPending}
              onClick={() => update.mutate('CLOSED')}
              aria-label={`Đóng yêu cầu của ${name}`}
            >
              Đóng yêu cầu
            </Button>
          </div>
        </div>
      )}
    </li>
  )
}

/**
 * Yêu cầu tư vấn (S-US4.2, FR-S21): lọc Mới / Đã liên hệ / Đã đóng, mỗi yêu cầu kèm thông tin người
 * gửi và kết quả test thử gần nhất; cập nhật trạng thái kèm ghi chú (lưu người và thời điểm xử lý).
 */
export default function ConsultationsPage() {
  const [status, setStatus] = useState<ConsultationStatus>('NEW')
  const requests = useQuery({
    queryKey: ['consultations', status],
    queryFn: () => listConsultations(status),
  })

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div className="space-y-1">
        <h1 className="font-serif text-2xl font-semibold">Yêu cầu tư vấn</h1>
        <p className="text-sm text-muted-foreground">
          Học viên gửi số điện thoại và khung giờ tiện liên hệ. Gọi lại, ghi chú kết quả rồi đánh
          dấu "Đã liên hệ" hoặc đóng yêu cầu.
        </p>
      </div>

      <div role="group" aria-label="Lọc theo trạng thái" className="flex gap-1">
        {FILTERS.map((value) => (
          <Button
            key={value}
            type="button"
            size="sm"
            variant={status === value ? 'default' : 'outline'}
            aria-pressed={status === value}
            onClick={() => setStatus(value)}
          >
            {CONSULTATION_STATUS_LABEL[value]}
          </Button>
        ))}
      </div>

      {requests.isError ? (
        <p role="alert" className="text-sm text-destructive">
          {errorMessage(requests.error)}
        </p>
      ) : !requests.data ? (
        <p className="text-sm text-muted-foreground">Đang tải…</p>
      ) : requests.data.length === 0 ? (
        <EmptyState
          title="Không có yêu cầu nào"
          description={`Chưa có yêu cầu ở trạng thái "${CONSULTATION_STATUS_LABEL[status]}".`}
        />
      ) : (
        <ul className="space-y-4" aria-label="Danh sách yêu cầu tư vấn">
          {requests.data.map((r) => (
            <RequestRow key={r.id} request={r} />
          ))}
        </ul>
      )}
    </div>
  )
}
