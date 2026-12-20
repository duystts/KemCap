-- Bảng tài liệu tri thức cho trợ lý AI RAG hỏi đáp website
CREATE TABLE ai_knowledge_doc
(
  id         UUID         NOT NULL PRIMARY KEY,
  title      VARCHAR(200) NOT NULL,
  category   VARCHAR(50)  NOT NULL
    CHECK (category IN ('GENERAL', 'BOOKING', 'BILLING', 'PLACEMENT', 'LEARNING', 'POLICY')),
  content    TEXT         NOT NULL,
  embedding  TEXT,
  active     BOOLEAN      NOT NULL DEFAULT true,
  created_at TIMESTAMPTZ  NOT NULL,
  updated_at TIMESTAMPTZ  NOT NULL
);

CREATE INDEX ai_knowledge_doc_active_idx ON ai_knowledge_doc (active, category);

INSERT INTO ai_knowledge_doc (id, title, category, content, embedding, active, created_at, updated_at)
VALUES
  ('a1000000-0000-0000-0000-000000000001',
   'Bài test đầu vào & đánh giá trình độ CEFR-J',
   'PLACEMENT',
   'Học viên mới hoặc học viên muốn kiểm tra lại trình độ có thể làm bài test đầu vào trực tuyến tại mục Test đầu vào. Hệ thống tự động chấm các kỹ năng Nghe, Đọc, Ngữ pháp & Từ vựng (kèm phần Viết/Nói do giáo viên chấm nếu có), phân tích chủ đề yếu và ước lượng vốn từ vựng theo chuẩn CEFR-J (A1, A2, B1, B2, trên B2).',
   NULL, true, NOW(), NOW()),
  ('a1000000-0000-0000-0000-000000000002',
   'Cách đặt lịch học 1 kèm 1',
   'BOOKING',
   'Sau khi gói học được kích hoạt (ACTIVE) và đã được phân công giáo viên phụ trách, học viên vào mục Đặt lịch để xem các khung giờ rảnh của giáo viên và chọn giờ học phù hợp. Một học viên dùng chung một giáo viên phụ trách cho các gói học đang hoạt động.',
   NULL, true, NOW(), NOW()),
  ('a1000000-0000-0000-0000-000000000003',
   'Chính sách hủy và đổi buổi học',
   'POLICY',
   'Học viên có thể hủy hoặc đổi lịch buổi học đã đặt trước thời hạn cutoff quy định (mặc định tối thiểu 12 giờ trước giờ học) để được hoàn lại 1 buổi vào gói học. Nếu hủy muộn sau thời hạn cutoff, buổi học có thể vẫn bị tính là đã sử dụng theo quy định trung tâm.',
   NULL, true, NOW(), NOW()),
  ('a1000000-0000-0000-0000-000000000004',
   'Gói học và ưu đãi giảm giá nhiều tháng',
   'BILLING',
   'Học viên có thể xem các gói đang mở bán ở mục Gói mở bán. Khi gói học có cấu hình ưu đãi đăng ký nhiều tháng (ví dụ 3 tháng -10%, 6 tháng -15%, 12 tháng -20%), số buổi học và thời hạn sử dụng sẽ tự động nhân theo số tháng và áp dụng mức giá đã chiết khấu.',
   NULL, true, NOW(), NOW()),
  ('a1000000-0000-0000-0000-000000000005',
   'Thanh toán và kích hoạt gói học',
   'BILLING',
   'Sau khi đăng ký gói học, đơn ghi danh sẽ ở trạng thái Chờ thanh toán (PENDING_PAYMENT). Học viên chuyển khoản theo hướng dẫn hoặc thanh toán trực tiếp cho giáo vụ. Ngay khi giáo vụ ghi nhận thanh toán đầu tiên và gói đã có giáo viên phụ trách, gói sẽ chuyển sang ACTIVE để đặt lịch.',
   NULL, true, NOW(), NOW()),
  ('a1000000-0000-0000-0000-000000000006',
   'Lớp học trực tuyến LiveKit và link phòng họp',
   'GENERAL',
   'Đến giờ học, học viên và giáo viên vào chi tiết buổi học để nhấn Vào lớp học trực tuyến (WebRTC LiveKit) hoặc mở link phòng họp ngoài do giáo viên cung cấp. Phòng học thường mở trước giờ bắt đầu một khoảng thời gian ngắn để kiểm tra micro và camera.',
   NULL, true, NOW(), NOW()),
  ('a1000000-0000-0000-0000-000000000007',
   'Lộ trình học tập cá nhân hóa',
   'LEARNING',
   'Dựa trên kết quả test đầu vào, hệ thống tạo bản nháp lộ trình học tập gồm các chặng khắc phục chủ đề yếu, mở rộng từ vựng và nâng cao kỹ năng. Giáo viên/giáo vụ có thể chỉnh sửa và duyệt lộ trình để học viên theo dõi tại mục Lộ trình hoặc dùng Trợ lý AI tạo kế hoạch luyện tập chi tiết theo số giờ rảnh mỗi tuần.',
   NULL, true, NOW(), NOW()),
  ('a1000000-0000-0000-0000-000000000008',
   'Tài khoản, bảo mật và quyền riêng tư',
   'POLICY',
   'Học viên dưới độ tuổi quy định cần sự đồng ý của phụ huynh trước khi kích hoạt tài khoản. Người dùng có thể xem dữ liệu cá nhân hoặc gửi yêu cầu xóa/ẩn danh hóa dữ liệu theo chính sách quyền riêng tư của nền tảng.',
   NULL, true, NOW(), NOW());
