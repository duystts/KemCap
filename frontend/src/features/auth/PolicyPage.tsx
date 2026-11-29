import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { authApi } from '@/lib/api/auth'
import { AuthCard } from './AuthCard'

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="space-y-1.5">
      <h2 className="font-semibold">{title}</h2>
      {children}
    </section>
  )
}

/**
 * Điều khoản sử dụng và chính sách xử lý dữ liệu cá nhân (FR-030 của 001, FR-S01 của 002).
 * Bản mẫu soạn theo Luật Bảo vệ dữ liệu cá nhân số 91/2025/QH15, nhóm dự án duyệt 2026-11 (T239).
 * Sửa nội dung có ý nghĩa thì tăng `app.privacy.policy-version` để người dùng đồng ý lại.
 */
export default function PolicyPage() {
  const policy = useQuery({ queryKey: ['auth', 'policy'], queryFn: authApi.policy })
  return (
    <AuthCard
      title="Điều khoản sử dụng và Chính sách xử lý dữ liệu cá nhân"
      subtitle={policy.data ? `Phiên bản ${policy.data.currentPolicyVersion}` : undefined}
    >
      <div className="space-y-4 text-sm leading-relaxed">
        <Section title="1. Phạm vi">
          <p>
            Chính sách này áp dụng cho mọi tài khoản trên nền tảng English 1-1 (học viên, giáo viên,
            giáo vụ) và được soạn theo Luật Bảo vệ dữ liệu cá nhân số 91/2025/QH15. Bạn cần đồng ý
            chính sách trước khi dùng tài khoản; khi chính sách thay đổi, hệ thống sẽ yêu cầu bạn
            đồng ý lại.
          </p>
        </Section>

        <Section title="2. Dữ liệu được thu thập">
          <ul className="list-disc space-y-1 pl-5">
            <li>
              Thông tin tài khoản: họ tên, email, số điện thoại (nếu có), ngày sinh, mật khẩu (chỉ
              lưu dạng đã mã hóa một chiều), cách tạo tài khoản (giáo vụ tạo hoặc tự đăng ký).
            </li>
            <li>
              Với người dưới 16 tuổi: thông tin đồng ý của cha mẹ hoặc người giám hộ (họ tên, quan
              hệ, cách liên hệ, ngày đồng ý).
            </li>
            <li>
              Dữ liệu học tập: hồ sơ năng lực, mục tiêu, lộ trình, lịch học, phiếu đánh giá sau
              buổi, bài tập và bài nộp, đánh giá sao buổi học.
            </li>
            <li>
              Bài kiểm tra: câu trả lời, bài tự luận, các từ bạn đánh dấu là không hiểu, điểm, kết
              quả theo kỹ năng và phần chẩn đoán điểm yếu.
            </li>
            <li>Yêu cầu tư vấn: số điện thoại, khung giờ mong muốn, ghi chú.</li>
            <li>Gói học đã đăng ký, các khoản đã thu và công nợ.</li>
            <li>
              Dữ liệu kỹ thuật: thời điểm đăng nhập; địa chỉ IP chỉ dùng tạm thời trong bộ nhớ để
              chống đăng ký và đăng nhập dò mật khẩu, không lưu lâu dài.
            </li>
          </ul>
        </Section>

        <Section title="3. Mục đích xử lý">
          <ul className="list-disc space-y-1 pl-5">
            <li>Tạo và xác thực tài khoản, bảo vệ tài khoản khỏi truy cập trái phép.</li>
            <li>
              Đánh giá trình độ, xây dựng và theo dõi lộ trình học, tổ chức buổi học 1 kèm 1. Đánh
              giá trình độ và điểm yếu dựa trên quy tắc chấm của trung tâm, không dùng trí tuệ nhân
              tạo.
            </li>
            <li>Gửi email xác thực, nhắc lịch, thông báo kết quả và thông báo về gói học.</li>
            <li>Tư vấn khóa học khi bạn gửi yêu cầu, quản lý ghi danh và học phí.</li>
          </ul>
          <p>Trung tâm không ghi hình buổi học và không dùng dữ liệu của bạn để quảng cáo.</p>
        </Section>

        <Section title="4. Ai được xem dữ liệu">
          <ul className="list-disc space-y-1 pl-5">
            <li>Bạn xem được dữ liệu của chính mình.</li>
            <li>
              Giáo viên chỉ xem học viên mình phụ trách. Giáo viên được giao chấm một bài kiểm tra
              chỉ thấy họ tên và bài làm đó.
            </li>
            <li>Giáo vụ của trung tâm xem để vận hành.</li>
          </ul>
        </Section>

        <Section title="5. Bên cung cấp dịch vụ cho trung tâm">
          <p>Một số dịch vụ nhận phần dữ liệu cần thiết để hoạt động:</p>
          <ul className="list-disc space-y-1 pl-5">
            <li>Máy chủ đặt tại Việt Nam lưu toàn bộ dữ liệu của hệ thống.</li>
            <li>
              Dịch vụ gửi email nhận địa chỉ email, họ tên và nội dung thư; nhà cung cấp này có thể
              đặt máy chủ ở ngoài Việt Nam.
            </li>
            <li>
              Phòng học trực tuyến xử lý hình ảnh và âm thanh trong buổi học: phòng họp do giáo viên
              chọn (ví dụ Google Meet, Zoom) theo chính sách của nhà cung cấp đó, hoặc phòng học
              tích hợp trên website khi trung tâm dùng cách này.
            </li>
            <li>
              Bản sao lưu cơ sở dữ liệu được lưu trên dịch vụ lưu trữ đám mây, có thể đặt ở ngoài
              Việt Nam, chỉ dùng để khôi phục khi có sự cố.
            </li>
          </ul>
        </Section>

        <Section title="6. Người dưới 16 tuổi">
          <p>
            Tài khoản của người dưới 16 tuổi chỉ được dùng sau khi giáo vụ ghi nhận đồng ý của cha
            mẹ hoặc người giám hộ. Trước khi có đồng ý, hệ thống chỉ gửi email xác thực địa chỉ
            email và không gửi email hay thông báo nào khác.
          </p>
        </Section>

        <Section title="7. Thời gian lưu">
          <p>
            Dữ liệu được lưu trong thời gian bạn dùng dịch vụ và cho tới khi bạn yêu cầu xóa. Số
            liệu buổi học, gói học và thanh toán được giữ ở dạng không định danh để báo cáo tài
            chính vẫn đúng.
          </p>
        </Section>

        <Section title="8. Quyền của bạn">
          <p>
            Bạn có quyền được biết, xem, yêu cầu sửa, rút lại sự đồng ý và yêu cầu xóa dữ liệu cá
            nhân của mình. Khi xóa, thông tin định danh và nội dung học tập (bài làm, bài tự luận,
            nhận xét, yêu cầu tư vấn, các từ đã đánh dấu) bị xóa và không khôi phục được; rút lại sự
            đồng ý đồng nghĩa với việc ngừng dùng tài khoản.
          </p>
        </Section>

        <Section title="9. Bảo vệ dữ liệu">
          <p>
            Kết nối được mã hóa (HTTPS), mật khẩu được mã hóa một chiều, mỗi người chỉ truy cập được
            phần dữ liệu đúng vai trò của mình, và hệ thống giới hạn số lần đăng ký, đăng nhập để
            chống dò mật khẩu.
          </p>
        </Section>

        <Section title="10. Nguồn dữ liệu tham khảo">
          <p>
            Mức CEFR của từ vựng dùng để ước lượng vốn từ lấy từ CEFR-J Vocabulary Profile (phiên
            bản 1.5), Phòng nghiên cứu Tono, Đại học Ngoại ngữ Tokyo.
          </p>
        </Section>

        <Section title="11. Liên hệ">
          <p>
            Mọi yêu cầu về dữ liệu cá nhân, bạn gửi cho giáo vụ của trung tâm. Giáo vụ ghi nhận ngày
            nhận yêu cầu và trả lời bạn khi đã xử lý.
          </p>
        </Section>
      </div>
    </AuthCard>
  )
}
