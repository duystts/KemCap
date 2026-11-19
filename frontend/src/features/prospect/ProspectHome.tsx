import { Link } from 'react-router'
import { useAuth } from '@/app/AuthProvider'
import { Card } from '@/components/ui/card'

const ENTRIES = [
  {
    to: '/student/placement',
    title: 'Làm test thử',
    text: 'Bài test ngắn giúp biết trình độ hiện tại theo từng kỹ năng.',
  },
  {
    to: '/student/offerings',
    title: 'Xem gói mở bán',
    text: 'Các gói học 1-1 đang nhận đăng ký, kèm số buổi và học phí.',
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
      {/* U7: thẻ ghi danh tự đăng ký đang chờ thanh toán đặt ở đây */}
      <div data-slot="pending-self-enrollment" />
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
