# Quickstart — kiểm chứng 003

## Chuẩn bị

- Docker chạy (Testcontainers + Postgres dev), JDK 21, Node theo `frontend/package.json`.
- Backend: `cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev,demo-seed` (có bài test đầu vào công khai và tài khoản demo).
- Frontend: `cd frontend && npm run dev`.

## Kiểm tự động

| Lệnh | Chứng minh |
|---|---|
| `cd backend && ./mvnw test -Dtest=PathDraftGeneratorTest` | ≥ 8 ca luật FR-P03–P07, tất định (SC-P02) |
| `./mvnw verify -Dit.test='PathDraft*IT'` | sinh khi hoàn tất, idempotent, lượt cũ không đè, duyệt/lưu trữ, bỏ, sinh lại, quyền 404 (SC-P04) |
| `./mvnw verify -Dit.test=AuthorizationMatrixIT` | ma trận quyền có endpoint mới |
| `./mvnw test -Dtest=ModularityTests` | ranh giới module |
| `cd frontend && npm test -- PathDraft` | panel nháp, hộp lý do, sinh lại |
| `npx playwright test self-signup-placement` | luồng đầy đủ tới học viên thấy lộ trình |

## Kiểm tay (khoảng 10 phút, SC-P03)

1. Đăng ký học viên mới, làm test đầu vào chỉ có câu trắc nghiệm, cố tình sai 2 chủ đề, đánh dấu vài từ. Nộp.
2. Đăng nhập giáo vụ → thông báo "Có bản nháp lộ trình" → mở hồ sơ học viên, tab Lộ trình: thấy tóm tắt chẩn đoán + 3 chặng đúng luật.
3. Đăng nhập học viên → `/student/learning-path`: chưa có lộ trình, không thấy nháp. Mở thẳng `/api/v1/students/{id}/path-draft` → 404.
4. Giáo vụ phân công giáo viên. Giáo viên thấy nhãn "Có lộ trình chờ duyệt", sửa một mục, đặt mốc, Duyệt.
5. Học viên nhận thông báo, thấy lộ trình kèm "Lập từ kết quả test đầu vào ngày …".
6. Giáo viên bấm "Sinh lại" → nháp mới; duyệt → bắt nhập lý do; lộ trình cũ nằm trong "Lộ trình đã lưu trữ".
