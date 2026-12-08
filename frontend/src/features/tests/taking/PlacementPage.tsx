import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { useMutation, useQuery } from '@tanstack/react-query'
import { ApiError } from '@/lib/api/client'
import { getPlacement, startPlacementAttempt } from '@/lib/api/tests'
import { Button } from '@/components/ui/button'
import { errorMessage } from '@/components/useApiErrorToast'

const linkButton =
  'inline-flex h-10 items-center justify-center rounded-[var(--radius)] px-4 text-sm font-medium'
const primaryLink = `${linkButton} bg-primary text-primary-foreground hover:opacity-90`
const outlineLink = `${linkButton} border border-border bg-white hover:bg-muted`

function formatDate(value: string): string {
  return new Date(value).toLocaleDateString('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
  })
}

/**
 * Màn giới thiệu test thử trình độ (S-US3.1, S-US3.8): chưa có bài thì mời tư vấn; đang dở thì
 * tiếp tục; chưa tới hạn làm lại thì báo ngày và cho xem kết quả gần nhất.
 */
export default function PlacementPage() {
  const navigate = useNavigate()
  const [startError, setStartError] = useState<string | null>(null)
  const info = useQuery({ queryKey: ['placement'], queryFn: getPlacement })

  const start = useMutation({
    mutationFn: startPlacementAttempt,
    onSuccess: (attempt) => navigate(`/student/attempts/${attempt.id}`),
    onError: (error) => {
      if (error instanceof ApiError && error.code === 'RETAKE_NOT_YET') {
        const next = error.details.nextAllowedAt
        setStartError(
          typeof next === 'string'
            ? `Bạn được làm lại từ ngày ${formatDate(next)}.`
            : errorMessage(error),
        )
        void info.refetch()
        return
      }
      setStartError(errorMessage(error))
    },
  })

  if (info.isError) {
    return (
      <p role="alert" className="text-sm text-destructive">
        {errorMessage(info.error)}
      </p>
    )
  }
  const data = info.data
  if (!data) return <p className="text-sm text-muted-foreground">Đang tải…</p>

  const lastResult = data.lastAttemptId && (
    <Link to={`/student/attempts/${data.lastAttemptId}/result`} className={outlineLink}>
      Xem kết quả gần nhất
    </Link>
  )
  const resume = data.inProgressAttemptId && (
    <Link to={`/student/attempts/${data.inProgressAttemptId}`} className={primaryLink}>
      Tiếp tục làm bài
    </Link>
  )

  if (!data.available) {
    // Bài công khai bị gỡ hoặc đổi khi còn lượt dở: lượt đó vẫn làm tiếp được (S-US3.1, FR-S15)
    if (resume || lastResult) {
      return (
        <div className="mx-auto max-w-2xl space-y-4">
          <h1 className="font-serif text-2xl font-semibold">Test thử trình độ</h1>
          <div className="space-y-3 rounded-xl border border-border bg-white p-5">
            <p>
              {resume
                ? 'Bạn còn một lượt làm bài dở. Bạn vẫn làm tiếp và nộp lượt này được.'
                : 'Hiện chưa mở bài test thử trình độ mới. Bạn vẫn xem được kết quả gần nhất.'}
            </p>
            <div className="flex flex-wrap gap-2">
              {resume}
              {lastResult}
            </div>
          </div>
        </div>
      )
    }
    return (
      <div className="mx-auto max-w-2xl space-y-4">
        <h1 className="font-serif text-2xl font-semibold">Test thử trình độ</h1>
        <div className="space-y-3 rounded-xl border border-border bg-white p-5">
          <p>Hiện chưa có bài test thử trình độ. Trung tâm sẽ mở bài test trong thời gian tới.</p>
          <p className="text-sm text-muted-foreground">
            Bạn có thể để lại số điện thoại để giáo vụ liên hệ tư vấn lộ trình học.
          </p>
          <Link to="/student/consultation" className={primaryLink}>
            Yêu cầu tư vấn
          </Link>
        </div>
      </div>
    )
  }

  return (
    <div className="mx-auto max-w-2xl space-y-5">
      <p className="text-sm text-muted-foreground">Test thử trình độ</p>
      <h1 className="font-serif text-2xl font-semibold">{data.testTitle}</h1>

      <section className="space-y-3 rounded-xl border border-border bg-white p-5">
        {data.description && <p className="whitespace-pre-wrap text-sm">{data.description}</p>}
        <dl className="grid grid-cols-2 gap-3 text-sm">
          <div>
            <dt className="text-muted-foreground">Thời gian làm bài</dt>
            <dd className="font-medium">
              {data.durationMinutes ? `${data.durationMinutes} phút` : 'Không giới hạn'}
            </dd>
          </div>
          <div>
            <dt className="text-muted-foreground">Số câu</dt>
            <dd className="font-medium">{data.questionCount ?? '—'} câu</dd>
          </div>
        </dl>
        <ul className="list-disc space-y-1 pl-5 text-sm">
          <li>Đồng hồ chạy theo giờ của hệ thống và không dừng khi bạn đóng trang.</li>
          <li>Câu trả lời được lưu tự động; tải lại trang hay mất mạng ngắn vẫn không mất bài.</li>
          <li>Hết giờ, bài được nộp tự động với các câu đã trả lời.</li>
          <li>
            Phần nghe có thể giới hạn số lần nghe; nếu không phát được, hãy bấm báo lỗi âm thanh.
          </li>
          <li>Bạn có thể đánh dấu những từ chưa hiểu; việc này không ảnh hưởng điểm.</li>
        </ul>
        <p className="rounded-lg bg-amber-50 px-3 py-2 text-sm">
          Đây là kết quả sơ bộ để bạn tham khảo, chưa phải kiểm tra đầu vào chính thức với giáo
          viên.
        </p>
      </section>

      {startError && (
        <p role="alert" className="text-sm text-destructive">
          {startError}
        </p>
      )}

      <div className="flex flex-wrap gap-2">
        {resume ? (
          resume
        ) : data.canStart ? (
          <Button type="button" onClick={() => start.mutate()} disabled={start.isPending}>
            {start.isPending ? 'Đang bắt đầu…' : 'Bắt đầu làm bài'}
          </Button>
        ) : (
          <p className="w-full text-sm">
            Bạn đã làm bài gần đây.{' '}
            {data.nextAllowedAt
              ? `Bạn được làm lại từ ngày ${formatDate(data.nextAllowedAt)}.`
              : 'Hiện chưa làm lại được.'}
          </p>
        )}
        {lastResult}
      </div>
    </div>
  )
}
