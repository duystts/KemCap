import { Link } from 'react-router'
import { BookOpen, Sparkles, Target } from 'lucide-react'
import { useAuth } from '@/app/AuthProvider'
import { Card } from '@/components/ui/card'
import { SelfEnrollmentCard } from './SelfEnrollmentCard'

const ENTRIES = [
  {
    to: '/student/placement',
    title: 'Làm test thử',
    text: 'Chọn mục tiêu học tập, làm bài test phù hợp năng lực và nhận lộ trình AI kèm gói gợi ý.',
  },
  {
    to: '/student/offerings',
    title: 'Xem gói mở bán',
    text: 'Các gói học 1-1 đang nhận đăng ký, kèm số buổi, ưu đãi nhiều tháng và học phí.',
  },
  {
    to: '/student/consultation',
    title: 'Yêu cầu tư vấn',
    text: 'Để lại số điện thoại, trung tâm sẽ gọi lại tư vấn lộ trình phù hợp.',
  },
]

/** Trang chào của học viên tiềm năng (002 FR-S05): ba lối vào bằng chữ, chưa có lịch học. */
export default function ProspectHome() {
  const { me } = useAuth()
  return (
    <div className="mx-auto max-w-3xl space-y-6 p-4 sm:p-6">
      <div className="space-y-1">
        <h1 className="text-2xl">Chào mừng {me?.fullName ?? 'bạn'}</h1>
        <p className="text-sm text-muted-foreground">
          Tài khoản của bạn đã sẵn sàng. Bắt đầu bằng một trong các bước dưới đây.
        </p>
      </div>

      <Card className="border-indigo-200 bg-gradient-to-br from-indigo-50/80 via-white to-white p-5 space-y-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="space-y-1">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-indigo-100 px-2.5 py-0.5 text-xs font-medium text-indigo-800">
              <Sparkles className="h-3.5 w-3.5" />
              Gợi ý cho tài khoản mới
            </span>
            <h2 className="font-serif text-lg font-semibold text-slate-900">
              Định hướng mục tiêu &amp; nhận lộ trình AI chỉ trong 3 bước
            </h2>
          </div>
          <Link
            to="/student/placement"
            className="inline-flex h-10 shrink-0 items-center justify-center rounded-[var(--radius)] bg-primary px-4 text-sm font-medium text-primary-foreground hover:opacity-90"
          >
            Chọn mục tiêu &amp; làm test ngay
          </Link>
        </div>

        <ol className="grid gap-3 text-xs sm:grid-cols-3">
          <li className="flex items-start gap-2 rounded-lg border border-indigo-100 bg-white/90 p-3">
            <Target className="mt-0.5 h-4 w-4 shrink-0 text-indigo-600" />
            <div>
              <p className="font-semibold text-slate-900">1. Chọn mục tiêu (Aim)</p>
              <p className="text-muted-foreground">
                IELTS, TOEIC, Giao tiếp hay Công sở — bài test tự điều chỉnh độ khó phù hợp.
              </p>
            </div>
          </li>
          <li className="flex items-start gap-2 rounded-lg border border-indigo-100 bg-white/90 p-3">
            <BookOpen className="mt-0.5 h-4 w-4 shrink-0 text-indigo-600" />
            <div>
              <p className="font-semibold text-slate-900">2. Test năng lực đầu vào</p>
              <p className="text-muted-foreground">
                Đánh giá CEFR từng kỹ năng, chủ đề yếu và ước lượng vốn từ vựng.
              </p>
            </div>
          </li>
          <li className="flex items-start gap-2 rounded-lg border border-indigo-100 bg-white/90 p-3">
            <Sparkles className="mt-0.5 h-4 w-4 shrink-0 text-indigo-600" />
            <div>
              <p className="font-semibold text-slate-900">3. Lộ trình AI &amp; gói gợi ý</p>
              <p className="text-muted-foreground">
                AI thiết kế các chặng học bám sát đích đến và đề xuất gói 1-1 tối ưu nhất.
              </p>
            </div>
          </li>
        </ol>
      </Card>

      <SelfEnrollmentCard />
      <div className="grid gap-4 sm:grid-cols-3">
        {ENTRIES.map((entry) => (
          <Link key={entry.to} to={entry.to} className="group block">
            <Card className="h-full space-y-2 transition-colors group-hover:border-primary">
              <h2 className="text-lg text-primary">{entry.title}</h2>
              <p className="text-sm text-muted-foreground">{entry.text}</p>
            </Card>
          </Link>
        ))}
      </div>
    </div>
  )
}
