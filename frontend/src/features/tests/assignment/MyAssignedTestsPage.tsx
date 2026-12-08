import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { useMutation, useQuery } from '@tanstack/react-query'
import { ApiError } from '@/lib/api/client'
import { listMyTestAssignments, startAssignmentAttempt } from '@/lib/api/tests'
import type { TestAssignment } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { errorMessage } from '@/components/useApiErrorToast'
import { assignmentStatusLabel, formatScore10, isOverdue } from './assignmentStatus'

const outlineLink =
  'inline-flex h-10 items-center justify-center rounded-[var(--radius)] border border-border bg-white px-4 text-sm font-medium hover:bg-muted'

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
 * Bài kiểm tra được giao (FR-S25, S-US5.2 AC1, S-US5.3): hạn làm, trạng thái, nhãn nộp trễ và
 * điểm 0–10; "Làm bài" bắt đầu hoặc mở lại lượt của lần giao rồi dùng trang làm bài chung.
 */
export default function MyAssignedTestsPage() {
  const navigate = useNavigate()
  const [error, setError] = useState<string | null>(null)
  const list = useQuery({ queryKey: ['me', 'test-assignments'], queryFn: listMyTestAssignments })

  const start = useMutation({
    mutationFn: (assignmentId: string) => startAssignmentAttempt(assignmentId),
    onSuccess: (attempt) => navigate(`/student/attempts/${attempt.id}`),
    onError: (err) => {
      // Lượt đã nộp ở thiết bị khác: mở kết quả thay vì báo lỗi
      if (
        err instanceof ApiError &&
        err.code === 'ATTEMPT_CLOSED' &&
        typeof err.details.attemptId === 'string'
      ) {
        navigate(`/student/attempts/${err.details.attemptId}/result`)
        return
      }
      setError(errorMessage(err))
    },
  })

  if (list.isError) {
    return (
      <p role="alert" className="text-sm text-destructive">
        {errorMessage(list.error)}
      </p>
    )
  }
  if (!list.data) return <p className="text-sm text-muted-foreground">Đang tải…</p>

  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <header className="space-y-1">
        <h1 className="font-serif text-2xl font-semibold">Bài kiểm tra được giao</h1>
        <p className="text-sm text-muted-foreground">
          Bài do giáo viên hoặc giáo vụ giao cho bạn. Câu trả lời được lưu tự động; nộp sau hạn vẫn
          được nhận nhưng bị đánh dấu nộp trễ.
        </p>
      </header>

      {error && (
        <p role="alert" className="text-sm text-destructive">
          {error}
        </p>
      )}

      {list.data.length === 0 ? (
        <p className="rounded-xl border border-border bg-white p-5 text-sm text-muted-foreground">
          Bạn chưa được giao bài kiểm tra nào.
        </p>
      ) : (
        <ul className="space-y-3">
          {list.data.map((a) => (
            <li key={a.id}>
              <AssignmentCard
                assignment={a}
                starting={start.isPending && start.variables === a.id}
                onStart={() => {
                  setError(null)
                  start.mutate(a.id)
                }}
              />
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

function AssignmentCard({
  assignment: a,
  starting,
  onStart,
}: {
  assignment: TestAssignment
  starting: boolean
  onStart: () => void
}) {
  const titleId = `assignment-${a.id}`
  const submitted = a.attemptStatus === 'AWAITING_GRADING' || a.attemptStatus === 'COMPLETED'
  return (
    <article
      aria-labelledby={titleId}
      className="space-y-3 rounded-xl border border-border bg-white p-5"
    >
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div className="space-y-0.5">
          <h2 id={titleId} className="font-serif text-lg font-semibold">
            {a.testTitle}
          </h2>
          {a.assignedByName && (
            <p className="text-sm text-muted-foreground">Người giao: {a.assignedByName}</p>
          )}
        </div>
        <div className="flex flex-wrap items-center gap-2 text-sm">
          <span className="rounded-full bg-muted px-2.5 py-0.5">{assignmentStatusLabel(a)}</span>
          {a.late && (
            <span className="rounded-full bg-red-50 px-2.5 py-0.5 font-medium text-destructive">
              Nộp trễ
            </span>
          )}
        </div>
      </div>

      <dl className="grid grid-cols-2 gap-3 text-sm sm:grid-cols-3">
        <div>
          <dt className="text-muted-foreground">Hạn làm</dt>
          <dd className="font-medium">{a.dueAt ? formatDateTime(a.dueAt) : 'Không có hạn'}</dd>
        </div>
        {a.submittedAt && (
          <div>
            <dt className="text-muted-foreground">Nộp lúc</dt>
            <dd className="font-medium">{formatDateTime(a.submittedAt)}</dd>
          </div>
        )}
        {submitted && (
          <div>
            <dt className="text-muted-foreground">Điểm</dt>
            <dd className="font-serif text-lg font-semibold">
              {a.score10 != null ? `${formatScore10(a.score10)}/10` : 'Đang chờ chấm'}
            </dd>
          </div>
        )}
      </dl>

      {isOverdue(a) && (
        <p className="text-sm text-amber-800">
          Đã quá hạn làm. Bạn vẫn nộp được, bài sẽ được đánh dấu nộp trễ.
        </p>
      )}

      <div className="flex flex-wrap gap-2">
        {submitted && a.attemptId ? (
          <Link to={`/student/attempts/${a.attemptId}/result`} className={outlineLink}>
            Xem kết quả
          </Link>
        ) : (
          <Button type="button" onClick={onStart} disabled={starting}>
            {starting
              ? 'Đang mở bài…'
              : a.attemptStatus === 'IN_PROGRESS'
                ? 'Tiếp tục làm bài'
                : 'Làm bài'}
          </Button>
        )}
      </div>
    </article>
  )
}
