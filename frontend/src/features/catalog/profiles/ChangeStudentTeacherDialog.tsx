import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { changeStudentTeacher } from '@/lib/api/catalog'
import { fetchUsers, type UserItem } from '@/lib/api/users'
import { Button } from '@/components/ui/button'
import { useApiErrorToast } from '@/components/useApiErrorToast'

interface ChangeStudentTeacherDialogProps {
  studentId: string
  /** Giáo viên phụ trách hiện tại; `null` là lần phân công đầu (không cần lý do). */
  currentTeacherId: string | null
  onClose: () => void
}

/**
 * Đổi giáo viên phụ trách theo học viên (FR-S32): một giáo viên cho mọi gói học chưa hủy. Buổi đã
 * đặt trong tương lai với giáo viên cũ bị hủy hệ thống, không trừ buổi (FR-006).
 */
export default function ChangeStudentTeacherDialog({
  studentId,
  currentTeacherId,
  onClose,
}: ChangeStudentTeacherDialogProps) {
  const queryClient = useQueryClient()
  const showError = useApiErrorToast()
  const [teacherId, setTeacherId] = useState('')
  const [reason, setReason] = useState('')
  const needsReason = currentTeacherId !== null

  const { data: teachers = [] } = useQuery({
    queryKey: ['users', 'TEACHER'],
    queryFn: () => fetchUsers({ role: 'TEACHER', status: 'ACTIVE' }),
  })

  const mutation = useMutation({
    mutationFn: () =>
      changeStudentTeacher(studentId, {
        teacherId,
        reason: reason.trim() || undefined,
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['enrollments'] })
      queryClient.invalidateQueries({ queryKey: ['enrollment'] })
      queryClient.invalidateQueries({ queryKey: ['teacher-history'] })
      queryClient.invalidateQueries({ queryKey: ['students'] })
      toast.success(
        needsReason
          ? 'Đã đổi giáo viên cho mọi gói học của học viên. Các buổi đã đặt với giáo viên cũ đã được hủy.'
          : 'Đã phân công giáo viên cho học viên.',
      )
      onClose()
    },
    onError: (err) => showError(err),
  })

  const canSubmit =
    teacherId !== '' && (!needsReason || reason.trim() !== '') && !mutation.isPending

  return (
    <div className="fixed inset-0 z-50 bg-black/50 flex items-center justify-center p-4">
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="change-teacher-title"
        className="bg-white rounded-2xl shadow-xl max-w-md w-full overflow-hidden"
      >
        <div className="p-5 border-b">
          <h2 id="change-teacher-title" className="text-lg font-bold text-slate-800">
            {needsReason ? 'Đổi giáo viên phụ trách' : 'Phân công giáo viên phụ trách'}
          </h2>
          <p className="text-xs text-slate-500 mt-1">
            Mỗi học viên có một giáo viên phụ trách cho mọi gói học chưa hủy.
            {needsReason &&
              ' Các buổi đã đặt trong tương lai với giáo viên cũ sẽ bị hủy và không trừ buổi.'}
          </p>
        </div>

        <form
          onSubmit={(e) => {
            e.preventDefault()
            if (canSubmit) mutation.mutate()
          }}
          className="p-6 space-y-4"
        >
          <div>
            <label
              htmlFor="change-teacher-select"
              className="block text-xs font-semibold text-slate-700 mb-1"
            >
              Giáo viên mới
            </label>
            <select
              id="change-teacher-select"
              value={teacherId}
              onChange={(e) => setTeacherId(e.target.value)}
              className="w-full px-3 py-2 text-sm border rounded-lg bg-white"
              required
            >
              <option value="">-- Chọn giáo viên --</option>
              {teachers
                .filter((t: UserItem) => t.id !== currentTeacherId)
                .map((t: UserItem) => (
                  <option key={t.id} value={t.id}>
                    {t.fullName} ({t.email})
                  </option>
                ))}
            </select>
          </div>

          {needsReason && (
            <div>
              <label
                htmlFor="change-teacher-reason"
                className="block text-xs font-semibold text-slate-700 mb-1"
              >
                Lý do đổi giáo viên
              </label>
              <textarea
                id="change-teacher-reason"
                rows={3}
                maxLength={2000}
                value={reason}
                onChange={(e) => setReason(e.target.value)}
                placeholder="Ví dụ: Giáo viên bận lịch dài hạn, học viên đề nghị đổi"
                className="w-full px-3 py-2 text-sm border rounded-lg bg-white"
                required
              />
            </div>
          )}

          <div className="pt-4 border-t flex justify-end gap-2">
            <Button type="button" variant="outline" onClick={onClose}>
              Hủy
            </Button>
            <Button type="submit" disabled={!canSubmit}>
              {mutation.isPending ? 'Đang lưu…' : 'Xác nhận'}
            </Button>
          </div>
        </form>
      </div>
    </div>
  )
}
