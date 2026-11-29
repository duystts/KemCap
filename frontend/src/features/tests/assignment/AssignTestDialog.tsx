import { useRef, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { createTestAssignment, listTests } from '@/lib/api/tests'
import { Button } from '@/components/ui/button'
import { errorMessage } from '@/components/useApiErrorToast'
import { useModalKeyboard } from '@/components/useModalKeyboard'

interface AssignTestDialogProps {
  studentId: string
  onClose: () => void
}

const PURPOSE_LABEL = { TEACHING: 'Dạy học', BOTH: 'Cả hai' } as const

/** Giờ hiện tại theo máy, dạng `datetime-local` (YYYY-MM-DDTHH:mm), làm `min` cho ô hạn làm. */
function nowLocalInput(): string {
  const d = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
}

/**
 * Giao bài kiểm tra cho học viên (FR-S25, S-US5.2): chỉ bài đã xuất bản, mục đích Dạy học hoặc Cả
 * hai; hạn làm tùy chọn; "Cho xem đáp án" chỉ với bài Dạy học (M-2, backend vẫn chặn bằng 422
 * REVEAL_NOT_ALLOWED). Hạn làm phải ở tương lai (kiểm ngay ở client, server vẫn kiểm). Esc để
 * đóng, focus giữ trong hộp thoại.
 */
export default function AssignTestDialog({ studentId, onClose }: AssignTestDialogProps) {
  const queryClient = useQueryClient()
  const [testId, setTestId] = useState('')
  const [dueAt, setDueAt] = useState('')
  const [reveal, setReveal] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [dueError, setDueError] = useState<string | null>(null)
  const dialogRef = useRef<HTMLDivElement>(null)
  useModalKeyboard(dialogRef, onClose)

  const tests = useQuery({
    queryKey: ['tests', 'assignable'],
    queryFn: () => listTests({ status: 'PUBLISHED' }),
  })
  const assignable = (tests.data ?? []).filter(
    (t) => t.status === 'PUBLISHED' && (t.purpose === 'TEACHING' || t.purpose === 'BOTH'),
  )
  const selected = assignable.find((t) => t.id === testId)
  const revealAllowed = selected?.purpose === 'TEACHING'

  const mutation = useMutation({
    mutationFn: () =>
      createTestAssignment({
        testId,
        studentId,
        ...(dueAt ? { dueAt: new Date(dueAt).toISOString() } : {}),
        revealAnswers: revealAllowed && reveal,
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['test-assignments', studentId] })
      toast.success('Đã giao bài kiểm tra. Học viên sẽ nhận được thông báo.')
      onClose()
    },
    onError: (err) => setError(errorMessage(err)),
  })

  const canSubmit = testId !== '' && !mutation.isPending

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
      <div
        ref={dialogRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="assign-test-title"
        className="w-full max-w-md overflow-hidden rounded-2xl bg-white shadow-xl"
      >
        <div className="border-b border-border p-5">
          <h2 id="assign-test-title" className="font-serif text-xl font-semibold">
            Giao bài kiểm tra
          </h2>
          <p className="mt-1 text-sm text-muted-foreground">
            Học viên làm bài trong mục "Bài kiểm tra được giao". Nộp sau hạn vẫn được nhận nhưng bị
            đánh dấu nộp trễ.
          </p>
        </div>

        {/* noValidate: thông báo lỗi hạn làm bằng tiếng Việt của trang, không dùng câu mặc định của trình duyệt */}
        <form
          noValidate
          onSubmit={(e) => {
            e.preventDefault()
            setError(null)
            if (dueAt && new Date(dueAt).getTime() <= Date.now()) {
              setDueError('Hạn làm phải sau thời điểm hiện tại.')
              return
            }
            if (canSubmit) mutation.mutate()
          }}
          className="space-y-4 p-5"
        >
          <div>
            <label htmlFor="assign-test" className="mb-1 block text-sm font-medium">
              Bài kiểm tra
            </label>
            <select
              id="assign-test"
              value={testId}
              onChange={(e) => {
                setTestId(e.target.value)
                setError(null)
                const next = assignable.find((t) => t.id === e.target.value)
                if (next?.purpose !== 'TEACHING') setReveal(false)
              }}
              className="w-full rounded-[var(--radius)] border border-border bg-white px-3 py-2 text-sm"
              required
            >
              <option value="">Chọn bài đã xuất bản</option>
              {assignable.map((t) => (
                <option key={t.id} value={t.id}>
                  {t.title} ({PURPOSE_LABEL[t.purpose as keyof typeof PURPOSE_LABEL]})
                </option>
              ))}
            </select>
            {tests.isSuccess && assignable.length === 0 && (
              <p className="mt-1 text-sm text-muted-foreground">
                Chưa có bài đã xuất bản với mục đích Dạy học hoặc Cả hai. Hãy soạn và xuất bản bài
                trong thư viện bài kiểm tra trước.
              </p>
            )}
          </div>

          <div>
            <label htmlFor="assign-due" className="mb-1 block text-sm font-medium">
              Hạn làm (không bắt buộc)
            </label>
            <input
              id="assign-due"
              type="datetime-local"
              value={dueAt}
              min={nowLocalInput()}
              onChange={(e) => {
                setDueAt(e.target.value)
                setDueError(null)
              }}
              aria-invalid={dueError ? true : undefined}
              aria-describedby={dueError ? 'assign-due-error' : undefined}
              className="w-full rounded-[var(--radius)] border border-border bg-white px-3 py-2 text-sm"
            />
            {dueError && (
              <p id="assign-due-error" role="alert" className="mt-1 text-sm text-destructive">
                {dueError}
              </p>
            )}
          </div>

          <div className="space-y-1">
            <label className="flex items-start gap-2 text-sm">
              <input
                type="checkbox"
                checked={revealAllowed && reveal}
                disabled={!revealAllowed}
                onChange={(e) => setReveal(e.target.checked)}
                className="mt-0.5"
              />
              <span>Cho xem đáp án và giải thích sau khi chấm xong</span>
            </label>
            {selected && !revealAllowed && (
              <p className="pl-6 text-xs text-muted-foreground">
                Chỉ bài mục đích Dạy học mới cho học viên xem đáp án, để giữ giá trị của đề dùng cho
                test đầu vào.
              </p>
            )}
          </div>

          {error && (
            <p role="alert" className="text-sm text-destructive">
              {error}
            </p>
          )}

          <div className="flex justify-end gap-2 border-t border-border pt-4">
            <Button type="button" variant="outline" onClick={onClose}>
              Đóng
            </Button>
            <Button type="submit" disabled={!canSubmit}>
              {mutation.isPending ? 'Đang giao…' : 'Giao bài'}
            </Button>
          </div>
        </form>
      </div>
    </div>
  )
}
