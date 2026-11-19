import { Link } from 'react-router'
import { AuthCard } from './AuthCard'

/** Người dưới 16 tuổi đã xác thực email, chờ trung tâm ghi đồng ý của phụ huynh (002 FR-S04). */
export default function GuardianPendingPage() {
  return (
    <AuthCard title="Chờ đồng ý của người giám hộ">
      <div className="space-y-3 text-sm">
        <p>
          Email của bạn đã được xác thực. Vì bạn chưa đủ 16 tuổi, trung tâm cần ghi nhận đồng ý của
          cha mẹ hoặc người giám hộ trước khi tài khoản được dùng.
        </p>
        <p>
          Trung tâm sẽ liên hệ với phụ huynh của bạn. Khi hoàn tất, bạn sẽ nhận được email báo tài
          khoản đã sẵn sàng và đăng nhập bằng mật khẩu đã đặt lúc đăng ký.
        </p>
      </div>
      <p className="text-center text-sm">
        <Link to="/login" className="text-primary hover:underline">
          Quay lại đăng nhập
        </Link>
      </p>
    </AuthCard>
  )
}
