# Quickstart — 002

Dựa trên `specs/001-personalized-english-tutoring/quickstart.md` (chạy local: Docker cho Postgres và Mailpit, `./mvnw spring-boot:run -Dspring-boot.run.profiles=local,demo-seed`, `npm run dev`).

## 1. Cấu hình mới

| Khóa | Mặc định | Ghi chú |
|---|---|---|
| `app.providers.storage` | `local` | `fake` trong profile test |
| `app.storage.local-dir` | `./data/files` | sao lưu cùng DB |
| `spring.servlet.multipart.max-file-size` / `max-request-size` | `20MB` / `21MB` | |
| `app.auth.email-verify-ttl` | `PT24H` | |
| `app.placement.retake-days` | `30` | |
| `app.enrollment.payment-instructions` | văn bản mẫu | hướng dẫn chuyển khoản |
| `app.ratelimit.register-per-ip-hour` | `5` | |
| `app.ratelimit.resend-per-email-hour` | `3` (cách nhau ≥ 60 giây) | dùng chung cho đăng ký và gửi lại link |
| `app.ratelimit.resend-per-ip-hour` | `10` | gửi lại link xác thực theo IP |
| `server.forward-headers-strategy` | (không đặt) | đặt `framework` khi chạy sau reverse proxy |

## 2. Dữ liệu demo (profile `demo-seed`)

- Một bài test đầu vào đã xuất bản, khoảng 20 câu: Ngữ pháp/Từ vựng, Đọc (1 nhóm đọc), Nghe (1 nhóm nghe có tệp mp3 ngắn trong `src/main/resources/demo/audio`), Viết (1 câu tự luận). Bài này được đặt làm test công khai.
- Một bài mục đích Dạy học.
- Hai gói đang mở bán cho tự đăng ký.

## 3. Kịch bản kiểm chứng (mỗi bước có IT hoặc e2e tương ứng)

1. Đăng ký bằng email mới (≥ 16 tuổi) → 202; Mailpit nhận email xác thực; đăng nhập trước khi xác thực → 403 `EMAIL_NOT_VERIFIED`.
2. Bấm link xác thực → `ACTIVE`; bấm lại link đó → 410; gửi lại link thì link cũ mất hiệu lực.
3. Đăng ký lại email đã hoạt động → 202 giống hệt bước 1; chủ email nhận thư báo (M-5).
4. Đăng ký 6 lần từ cùng IP trong một giờ → lần thứ 6 nhận 429.
5. Đăng ký người 14 tuổi → email xác thực vẫn đến; sau khi xác thực, đăng nhập nhận 403 `GUARDIAN_CONSENT_PENDING`; giáo vụ nhận thông báo; giáo vụ ghi đồng ý người giám hộ → `ACTIVE`, người dùng nhận email.
6. Học viên tiềm năng: `GET /me/student-status` → `prospect: true`; đặt lịch bị chặn.
7. Giáo vụ soạn bài đủ 4 loại câu và tải âm thanh lên; xuất bản bài có lỗi → 422 kèm danh sách lỗi; sửa rồi xuất bản → phiên bản 1.
8. Làm test đầu vào: tải lại trang thì đồng hồ không đặt lại; nghe quá `maxPlays` → 409; JSON đề không chứa đáp án.
9. Để hết giờ → job tự nộp; kết quả có CEFR theo kỹ năng, mức tổng, "Đang chờ chấm" với Viết; không có đáp án.
10. Giáo vụ giao giáo viên chấm → giáo viên chấm câu tự luận → lượt `COMPLETED`, người làm nhận email.
11. Làm lại ngay → 409 `RETAKE_NOT_YET`; giáo vụ cho làm lại sớm → làm được một lượt.
12. Gửi yêu cầu tư vấn → giáo vụ thấy trong vòng 5 giây kèm thông báo; gửi yêu cầu thứ hai → 409.
13. Tự ghi danh gói đang mở bán → `PENDING_PAYMENT`, `teacherId` null, có công nợ; ghi danh thêm → 409; ghi nhận thanh toán khi chưa có giáo viên → 409 `ENROLLMENT_TEACHER_REQUIRED`; phân công giáo viên rồi thanh toán → `ACTIVE`, `prospect: false`, đặt lịch được.
14. Tự hủy ghi danh chờ thanh toán → `CANCELLED`, bị loại khỏi tổng công nợ.
15. Giáo viên giao bài Dạy học kèm "cho xem đáp án" → học viên làm, giáo viên chấm → điểm 0–10 có trong trang tiến bộ, đáp án hiện. Giao bài mục đích Cả hai kèm "cho xem đáp án" → 422.
16. Giáo viên khác cố giao bài hoặc xem lượt làm của học viên không thuộc mình → 404.
17. Ẩn danh hóa học viên đã làm test và gửi yêu cầu tư vấn → văn bản tự luận, nhận xét, số điện thoại bị xóa; điểm vẫn còn.
18. `ModularityTests` xanh (không vòng phụ thuộc).

## 4. Lệnh

```bash
cd backend && ./mvnw -B spotless:apply verify
cd frontend && npm run lint && npx prettier --check src && npm run test -- --run && npm run build
```
