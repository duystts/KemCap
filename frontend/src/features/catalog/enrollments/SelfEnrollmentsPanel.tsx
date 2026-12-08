import { useState } from 'react'
import { Link } from 'react-router'
import { useQueries, useQuery } from '@tanstack/react-query'
import { listEnrollments } from '@/lib/api/catalog'
import { fetchUser } from '@/lib/api/users'
import { Button } from '@/components/ui/button'
import { errorMessage } from '@/components/useApiErrorToast'
import ChangeStudentTeacherDialog from '@/features/catalog/profiles/ChangeStudentTeacherDialog'

const formatVnd = (amount: number) => amount.toLocaleString('vi-VN') + ' đ'

/**
 * Ghi danh tự đăng ký chưa có giáo viên (S-US4.6, FR-S23): giáo vụ phân công giáo viên theo học viên
 * (FR-S32, `PUT /students/{id}/teacher`) trước khi ghi nhận thanh toán. Mỗi học viên một dòng vì
 * giáo viên gán cho học viên, không cho từng gói.
 */
export function SelfEnrollmentsPanel() {
  const [assigning, setAssigning] = useState<string | null>(null)
  const enrollments = useQuery({
    queryKey: ['enrollments', 'self-missing-teacher'],
    queryFn: () => listEnrollments({ source: 'SELF', teacherMissing: true }),
  })
  const items = (enrollments.data ?? []).filter((e) => e.status === 'PENDING_PAYMENT')
  const studentIds = [...new Set(items.map((e) => e.studentId))]
  const users = useQueries({
    queries: studentIds.map((id) => ({
      queryKey: ['user', id],
      queryFn: () => fetchUser(id),
      staleTime: 5 * 60_000,
    })),
  })
  const nameOf = (id: string) =>
    users.find((u) => u.data?.id === id)?.data?.fullName ?? `Học viên ${id.slice(0, 8)}…`

  return (
    <section
      aria-labelledby="self-enrollments-title"
      className="bg-white rounded-xl border p-5 space-y-3"
    >
      <div className="space-y-1">
        <h2 id="self-enrollments-title" className="font-serif text-lg font-semibold">
          Tự đăng ký chờ phân công giáo viên
        </h2>
        <p className="text-sm text-muted-foreground">
          Học viên tự đăng ký khi chưa có giáo viên phụ trách. Phân công trước khi ghi nhận thanh
          toán; giáo viên dùng chung cho mọi gói của học viên.
        </p>
      </div>
      {enrollments.isError ? (
        <p role="alert" className="text-sm text-destructive">
          {errorMessage(enrollments.error)}
        </p>
      ) : !enrollments.data ? (
        <p className="text-sm text-muted-foreground">Đang tải…</p>
      ) : items.length === 0 ? (
        <p className="text-sm text-muted-foreground">Không có ghi danh nào cần phân công.</p>
      ) : (
        <ul className="divide-y" aria-label="Ghi danh tự đăng ký chưa có giáo viên">
          {studentIds.map((studentId) => {
            const mine = items.filter((e) => e.studentId === studentId)
            const name = nameOf(studentId)
            return (
              <li
                key={studentId}
                className="flex flex-wrap items-center justify-between gap-3 py-3"
              >
                <div className="space-y-0.5 text-sm">
                  <Link
                    to={`/admin/students/${studentId}`}
                    className="font-medium underline-offset-2 hover:underline"
                  >
                    {name}
                  </Link>
                  {mine.map((e) => (
                    <p key={e.id} className="text-xs text-muted-foreground">
                      <Link
                        to={`/admin/enrollments/${e.id}`}
                        className="underline-offset-2 hover:underline"
                      >
                        {e.sessionsTotal} buổi × {e.sessionMinutes} phút
                        {e.priceVnd != null && ` · ${formatVnd(e.priceVnd)}`}
                      </Link>
                    </p>
                  ))}
                </div>
                <Button
                  size="sm"
                  onClick={() => setAssigning(studentId)}
                  aria-label={`Phân công giáo viên cho ${name}`}
                >
                  Phân công giáo viên
                </Button>
              </li>
            )
          })}
        </ul>
      )}
      {assigning && (
        <ChangeStudentTeacherDialog
          studentId={assigning}
          currentTeacherId={null}
          onClose={() => setAssigning(null)}
        />
      )}
    </section>
  )
}
