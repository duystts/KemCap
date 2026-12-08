import { useState } from 'react'
import { Link } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { useAuth } from '@/app/AuthProvider'
import { assignGrader, listGradingAttempts } from '@/lib/api/tests'
import { fetchUsers } from '@/lib/api/users'
import type { AttemptSource, AttemptStatus, GradingItem } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { errorMessage, useApiErrorToast } from '@/components/useApiErrorToast'

const SOURCE_LABEL: Record<AttemptSource, string> = {
  PLACEMENT: 'Test đầu vào',
  ASSIGNMENT: 'Bài được giao',
}

const selectClass =
  'h-9 rounded-[var(--radius)] border border-border bg-white px-2 text-sm outline-none focus:border-primary'

function formatDateTime(value: string): string {
  return value
    ? new Date(value).toLocaleString('vi-VN', {
        day: '2-digit',
        month: '2-digit',
        year: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
      })
    : '—'
}

/**
 * Danh sách lượt làm chờ chấm (S-US3.6, S-US3.7). Giáo vụ thấy tất cả và giao giáo viên chấm lượt
 * test đầu vào; giáo viên chỉ thấy lượt được giao hoặc thuộc học viên mình phụ trách (lọc ở BE).
 */
export default function GradingQueuePage() {
  const { me } = useAuth()
  const isAdmin = me?.role === 'ADMIN'
  const base = isAdmin ? '/admin' : '/teacher'
  const [status, setStatus] = useState<AttemptStatus>('AWAITING_GRADING')
  const [source, setSource] = useState<AttemptSource | ''>('')

  const list = useQuery({
    queryKey: ['grading', status, source],
    queryFn: () => listGradingAttempts({ status, source: source || undefined }),
  })
  const teachers = useQuery({
    queryKey: ['users', 'TEACHER', 'ACTIVE'],
    queryFn: () => fetchUsers({ role: 'TEACHER', status: 'ACTIVE' }),
    enabled: isAdmin,
  })

  return (
    <div className="mx-auto max-w-6xl space-y-5">
      <div className="space-y-1">
        <h1 className="font-serif text-2xl font-semibold">Chấm bài</h1>
        <p className="text-sm text-muted-foreground">
          Lượt làm có câu tự luận cần chấm. Người làm nhận thông báo khi chấm xong câu cuối.
        </p>
      </div>

      <div className="flex flex-wrap gap-3">
        <label className="flex items-center gap-2 text-sm">
          Trạng thái
          <select
            className={selectClass}
            value={status}
            onChange={(e) => setStatus(e.target.value as AttemptStatus)}
          >
            <option value="AWAITING_GRADING">Chờ chấm</option>
            <option value="COMPLETED">Đã chấm xong</option>
          </select>
        </label>
        <label className="flex items-center gap-2 text-sm">
          Nguồn
          <select
            className={selectClass}
            value={source}
            onChange={(e) => setSource(e.target.value as AttemptSource | '')}
          >
            <option value="">Tất cả</option>
            <option value="PLACEMENT">Test đầu vào</option>
            <option value="ASSIGNMENT">Bài được giao</option>
          </select>
        </label>
      </div>

      {list.isError ? (
        <p role="alert" className="text-sm text-destructive">
          {errorMessage(list.error)}
        </p>
      ) : !list.data ? (
        <p className="text-sm text-muted-foreground">Đang tải…</p>
      ) : list.data.length === 0 ? (
        <p className="rounded-xl border border-dashed border-border bg-white p-6 text-center text-sm text-muted-foreground">
          Không có lượt làm nào.
        </p>
      ) : (
        <div className="overflow-x-auto rounded-xl border border-border bg-white">
          <table className="w-full text-left text-sm">
            <thead className="border-b border-border text-muted-foreground">
              <tr>
                <th scope="col" className="px-4 py-3 font-medium">
                  Học viên
                </th>
                <th scope="col" className="px-4 py-3 font-medium">
                  Bài
                </th>
                <th scope="col" className="px-4 py-3 font-medium">
                  Nguồn
                </th>
                <th scope="col" className="px-4 py-3 font-medium">
                  Nộp lúc
                </th>
                <th scope="col" className="px-4 py-3 font-medium">
                  Câu chờ chấm
                </th>
                <th scope="col" className="px-4 py-3 font-medium">
                  Người chấm
                </th>
                <th scope="col" className="px-4 py-3">
                  <span className="sr-only">Thao tác</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {list.data.map((item) => (
                <QueueRow
                  key={item.attemptId}
                  item={item}
                  base={base}
                  isAdmin={isAdmin}
                  teachers={teachers.data ?? []}
                />
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}

function QueueRow({
  item,
  base,
  isAdmin,
  teachers,
}: {
  item: GradingItem
  base: string
  isAdmin: boolean
  teachers: { id: string; fullName: string }[]
}) {
  const queryClient = useQueryClient()
  const showError = useApiErrorToast()
  const [teacherId, setTeacherId] = useState(item.graderId ?? '')
  const assign = useMutation({
    mutationFn: () => assignGrader(item.attemptId, teacherId),
    onSuccess: () => {
      toast.success('Đã giao chấm.')
      void queryClient.invalidateQueries({ queryKey: ['grading'] })
    },
    onError: showError,
  })
  const graderName =
    item.graderName ?? teachers.find((t) => t.id === item.graderId)?.fullName ?? null
  const canAssign = isAdmin && item.source === 'PLACEMENT' && item.status === 'AWAITING_GRADING'

  return (
    <tr className="border-b border-border align-top last:border-0">
      <th scope="row" className="px-4 py-3 font-medium">
        {item.studentName}
      </th>
      <td className="px-4 py-3">
        <div>{item.testTitle}</div>
        {item.audioIssueReported && (
          <div className="mt-1 inline-block rounded bg-amber-100 px-1.5 py-0.5 text-xs text-amber-800">
            Báo lỗi âm thanh
          </div>
        )}
      </td>
      <td className="px-4 py-3">{SOURCE_LABEL[item.source]}</td>
      <td className="px-4 py-3 whitespace-nowrap">{formatDateTime(item.submittedAt)}</td>
      <td className="px-4 py-3 tabular-nums">{item.pendingQuestions}</td>
      <td className="px-4 py-3">
        <div className="space-y-1.5">
          <div className="text-sm">
            {graderName ? (
              `Người chấm: ${graderName}`
            ) : (
              <span className="text-muted-foreground">Chưa giao</span>
            )}
          </div>
          {canAssign && (
            <div className="flex flex-wrap items-center gap-1.5">
              <select
                aria-label="Giáo viên chấm"
                className={selectClass}
                value={teacherId}
                onChange={(e) => setTeacherId(e.target.value)}
              >
                <option value="">Chọn giáo viên</option>
                {teachers.map((t) => (
                  <option key={t.id} value={t.id}>
                    {t.fullName}
                  </option>
                ))}
              </select>
              <Button
                type="button"
                size="sm"
                variant="outline"
                disabled={!teacherId || teacherId === item.graderId || assign.isPending}
                onClick={() => assign.mutate()}
              >
                Giao chấm
              </Button>
            </div>
          )}
        </div>
      </td>
      <td className="px-4 py-3 text-right">
        <Link
          to={`${base}/grading/${item.attemptId}`}
          className="inline-flex h-8 items-center rounded-[var(--radius)] bg-primary px-3 text-sm font-medium text-primary-foreground hover:opacity-90"
        >
          {item.status === 'COMPLETED' ? 'Xem' : 'Chấm'}
        </Link>
      </td>
    </tr>
  )
}
