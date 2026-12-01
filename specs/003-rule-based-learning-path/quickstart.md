# Quickstart — kiểm chứng 003

## Chuẩn bị

- Docker chạy (Testcontainers cho IT; Postgres + Mailpit cho chạy tay/e2e), JDK 21, Node theo
  `frontend/package.json`. Windows: nếu `./mvnw` báo lỗi class version thì
  `export JAVA_HOME="/c/Program Files/Java/jdk-21.0.12"`.
- Hạ tầng dev: `docker compose up -d postgres mailpit` (Mailpit: http://localhost:8025).
- Backend: `cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local,demo-seed` (http://localhost:8080;
  có bài test đầu vào công khai và tài khoản demo `admin@demo.local`, `teacher1@demo.local`, mật khẩu
  `Demo@1234`).
- Frontend: `cd frontend && npm run dev` (http://localhost:5173, `.env` có `VITE_USE_MOCKS=false`).
- Máy ít RAM: không chạy Maven và Vitest/Playwright cùng lúc; tắt backend/frontend sau khi kiểm.

## Kiểm tự động

| Lệnh | Chứng minh |
|---|---|
| `cd backend && ./mvnw test -Dtest=PathDraftGeneratorTest` | ≥ 8 ca luật FR-P03–P07, tất định (SC-P02) |
| `cd backend && ./mvnw verify -Dit.test='PathDraft*IT'` | sinh khi hoàn tất, idempotent, lượt cũ không đè, duyệt/lưu trữ, bỏ, sinh lại, quyền 404 (SC-P04) |
| `cd backend && ./mvnw verify -Dit.test=AuthorizationMatrixIT` | ma trận quyền có endpoint mới |
| `cd backend && ./mvnw test -Dtest=ModularityTests` | ranh giới module |
| `cd backend && ./mvnw verify` | toàn bộ unit + IT (Testcontainers) + `ModularityTests` |
| `cd frontend && npx vitest run PathDraft` | panel nháp, hộp lý do, sinh lại |
| `cd frontend && npx vitest run src/features/notifications` | nhãn thông báo "Bản nháp lộ trình" / "Lộ trình học", link mở đúng trang |
| `cd frontend && npm run lint && npx vitest run && npm run build` | FE xanh |
| `cd frontend && npx playwright test self-signup-placement` | luồng đầy đủ tới học viên thấy lộ trình (cần backend `local,demo-seed`, Postgres, Mailpit, frontend dev đang chạy) |

Playwright dùng Chrome cài trên máy (`channel: 'chrome'`). Mỗi lần chạy tạo 2 học viên tự đăng ký; giới
hạn 5 lần đăng ký/IP/giờ, khởi động lại backend để xóa bộ đếm nếu chạy lại nhiều lần. Phần 003 trong
spec chỉ chạy ở khung máy tính: giáo vụ nhận thông báo nháp → phân công `teacher1` + thu học phí gói tự
ghi danh → `teacher1` duyệt nháp → học viên thấy "Lập từ kết quả test đầu vào ngày …".

## Kiểm tay (khoảng 10 phút, SC-P03)

1. Đăng ký học viên mới (`/register`, xác thực bằng link trong Mailpit), làm test đầu vào chỉ có câu trắc
   nghiệm, cố tình sai 2 chủ đề, đánh dấu vài từ. Nộp.
2. Đăng nhập giáo vụ → chuông thông báo, mục có nhãn "Bản nháp lộ trình" ("Có bản nháp lộ trình cho …") →
   mở hồ sơ học viên, tab Lộ trình (`/admin/students/{id}?tab=path`): thấy tóm tắt chẩn đoán + 3 chặng đúng luật.
3. Đăng nhập học viên → `/student/learning-path`: chưa có lộ trình, không thấy nháp (học viên tiềm năng bị
   đưa về trang chào). Mở thẳng `/api/v1/students/{id}/path-draft` → 404.
4. Giáo vụ: tab "Gói học & Ghi danh" → "Chi tiết & Học phí" → "Phân công giáo viên" → "Thu học phí".
   Giáo viên → "Học viên của tôi" thấy nhãn "Có lộ trình chờ duyệt", sửa một mục, đặt mốc, Lưu, Duyệt.
5. Học viên nhận thông báo "Lộ trình học của bạn đã sẵn sàng" (link `/student/learning-path`), thấy lộ
   trình kèm "Lập từ kết quả test đầu vào ngày …".
6. Giáo viên bấm "Sinh lại" → nháp mới; duyệt → bắt nhập lý do; lộ trình cũ nằm trong "Lộ trình đã lưu trữ".
