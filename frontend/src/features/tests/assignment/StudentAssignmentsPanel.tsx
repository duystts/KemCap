import { useState } from 'react'
import { Link } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { cancelTestAssignment, listTestAssignments } from '@/lib/api/tests'
import type { TestAssignment } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { errorMessage, useApiErrorToast } from '@/components/useApiErrorToast'
import AssignTestDialog from './AssignTestDialog'
import { assignmentStatusLabel, formatScore10 } from './assignmentStatus'

interface StudentAssignmentsPanelProps {
  studentId: string
  /** Người đang xem (giáo vụ hủy được mọi lần giao, giáo viên chỉ lần mình giao). */
  viewerId: string
  isAdmin: boolean
}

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
 * Bài kiểm tra đã giao cho một học viên (FR-S25, S-US5.2) ở hồ sơ học viên: giao bài mới, xem
 * trạng thái/điểm, mở bài làm để chấm, hủy lần giao chưa có lượt làm.
 */
export default function StudentAssignmentsPanel({
  studentId,
  viewerId,
  isAdmin,
}: StudentAssignmentsPanelProps) {
  const queryClient = useQueryClient()
  const showError = useApiErrorToast()
  const [dialogOpen, setDialogOpen] = useState(false)
  const list = useQuery({
    queryKey: ['test-assignments', studentId],
    queryFn: () => listTestAssignments(studentId),
  })

  const cancel = useMutation({
    mutationFn: (id: string) => cancelTestAssignment(id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['test-assignments', studentId] })
      toast.success('Đã hủy lần giao bài.')
    },
    onError: (err) => showError(err),
  })

  const canCancel = (a: TestAssignment) =>
    !a.cancelledAt && !a.attemptId && (isAdmin || a.assignedBy === viewerId)
  const gradingBase = isAdmin ? '/admin/grading' : '/teacher/grading'

  return (
    <section
      aria-labelledby="student-assignments-title"
      className="space-y-4 rounded-xl border border-border bg-white p-5"
    >
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 id="student-assignments-title" className="font-serif text-xl font-semibold">
            Bài kiểm tra được giao
          </h2>
          <p className="mt-0.5 text-sm text-muted-foreground">
            Học viên nhận thông báo khi được giao bài. Chỉ hủy được bài học viên chưa bắt đầu làm.
          </p>
        </div>
        <Button size="sm" onClick={() => setDialogOpen(true)}>
          Giao bài kiểm tra
        </Button>
      </div>

      {list.isError ? (
        <p role="alert" className="text-sm text-destructive">
          {errorMessage(list.error)}
        </p>
      ) : !list.data ? (
        <p className="text-sm text-muted-foreground">Đang tải…</p>
      ) : list.data.length === 0 ? (
        <p className="text-sm text-muted-foreground">
          Chưa giao bài kiểm tra nào cho học viên này.
        </p>
      ) : (
        <div className="overflow-x-auto">
          <table aria-label="Lần giao bài kiểm tra" className="w-full text-left text-sm">
            <thead className="border-b border-border text-muted-foreground">
              <tr>
                <th className="py-2 pr-3 font-medium">Bài</th>
                <th className="py-2 pr-3 font-medium">Hạn làm</th>
                <th className="py-2 pr-3 font-medium">Trạng thái</th>
                <th className="py-2 pr-3 font-medium">Điểm</th>
                <th className="py-2 font-medium">
                  <span className="sr-only">Thao tác</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {list.data.map((a) => (
                <tr key={a.id} className="border-b border-border last:border-0">
                  <td className="py-2 pr-3">
                    <p className="font-medium">{a.testTitle}</p>
                    <p className="text-xs text-muted-foreground">
                      {a.assignedByName ? `${a.assignedByName} giao` : 'Đã giao'}
                      {a.revealAnswers && ' · cho xem đáp án'}
                    </p>
                  </td>
                  <td className="py-2 pr-3">{a.dueAt ? formatDateTime(a.dueAt) : 'Không có'}</td>
                  <td className="py-2 pr-3">
                    {assignmentStatusLabel(a)}
                    {a.late && <span className="ml-2 font-medium text-destructive">Nộp trễ</span>}
                  </td>
                  <td className="py-2 pr-3 tabular-nums">
                    {a.score10 != null ? `${formatScore10(a.score10)}/10` : '—'}
                  </td>
                  <td className="py-2 text-right">
                    {a.attemptId &&
                      (a.attemptStatus === 'AWAITING_GRADING' ||
                        a.attemptStatus === 'COMPLETED') && (
                        <Link
                          to={`${gradingBase}/${a.attemptId}`}
                          className="text-primary underline underline-offset-2"
                        >
                          {a.attemptStatus === 'AWAITING_GRADING' ? 'Chấm bài' : 'Xem bài làm'}
                        </Link>
                      )}
                    {canCancel(a) && (
                      <Button
                        variant="outline"
                        size="sm"
                        disabled={cancel.isPending}
                        onClick={() => {
                          if (window.confirm(`Hủy lần giao bài "${a.testTitle}"?`)) {
                            cancel.mutate(a.id)
                          }
                        }}
                      >
                        Hủy giao
                      </Button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {dialogOpen && (
        <AssignTestDialog studentId={studentId} onClose={() => setDialogOpen(false)} />
      )}
    </section>
  )
}
