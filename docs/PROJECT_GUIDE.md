# KemCap — Tài liệu tổng hợp kiến trúc & phát triển

Tài liệu này tóm tắt các nguyên tắc kiến trúc, ranh giới module, cơ chế xác thực và danh mục tài liệu kỹ thuật cốt lõi của dự án **English 1-1 Platform (KemCap)** để phục vụ phát triển Backend, Web Frontend và Mobile App (Flutter).

---

## 1. Tổng quan công nghệ

| Thành phần | Công nghệ chính |
|---|---|
| **Backend** | Java 21, Spring Boot 4.1, Spring Modulith, Spring Security + JWT (HS256), Spring Data JPA, Flyway, PostgreSQL |
| **Web Frontend** | React + Vite + TypeScript + Tailwind CSS |
| **Mobile (kế hoạch)** | Flutter (cho Học viên & Giáo viên), gọi trực tiếp `/api/v1` |
| **Video Classroom** | LiveKit (qua port `VideoRoomProvider`; hỗ trợ adapter `livekit`, `external-link`, `fake`) |
| **Email & Storage** | Adapter qua port; local dùng Mailpit (`http://localhost:8025`) và lưu file cục bộ (`./data/files`) |
| **Triển khai** | Docker Compose + Caddy reverse proxy trên VPS |

---

## 2. Kiến trúc Backend (Spring Modulith)

Backend là **một ứng dụng Modular Monolith** gồm các module độc lập:

| Module | Trách nhiệm |
|---|---|
| `identity` | Tài khoản, đăng nhập/đăng xuất, tự đăng ký, xác thực email, quên mật khẩu, đồng ý chính sách & người giám hộ, quyền chủ thể dữ liệu |
| `catalog` | Hồ sơ học viên/giáo viên, khóa học, gói học, bậc giảm giá, ghi danh, bộ đếm buổi, gia hạn |
| `scheduling` | Lịch rảnh giáo viên, đặt/hủy/đổi lịch, trạng thái buổi học, phòng học video, báo cáo số buổi đã dạy |
| `learning` | Test đầu vào (placement test + audio), năng lực, mục tiêu, lộ trình cá nhân hóa, phiếu đánh giá sau buổi, bài tập, từ vựng, tiến bộ, đánh giá sao |
| `billing` | Thanh toán, công nợ, báo cáo doanh thu |
| `notification` | Email và thông báo trong hệ thống (in-app), chống gửi trùng, retry |
| `ai` | Knowledge base & tính năng AI (qua abstraction Spring AI) |
| `shared` | Security, xử lý lỗi chuẩn Problem Details, rate limit, hạ tầng dùng chung |

### Nguyên tắc bắt buộc
1. **Ranh giới module nghiêm ngặt**: Module **không** truy cập trực tiếp entity, repository hay bảng DB của module khác. Giao tiếp chỉ qua public API (ở package gốc của module) hoặc Spring application events. `ModularityTests` (`ApplicationModules.verify()`) chạy trong CI và sẽ fail build nếu vi phạm.
2. **Ports & Adapters**: Mọi dịch vụ ngoài (video, email, storage, AI) phải đi qua interface (port) của domain và có bản `fake` cho local/test.
3. **Database & Migration**: Mọi thay đổi schema phải qua file Flyway migration mới; **không sửa** migration đã merge. Integration test dùng PostgreSQL thật qua Testcontainers.
4. **Bảo mật & Dữ liệu cá nhân**:
   - Phân quyền theo vai trò (`ADMIN`, `TEACHER`, `STUDENT`, `PROSPECT`) kiểm tra ở backend bằng `@PreAuthorize`; mọi endpoint mới trong `/api/v1` (trừ `/auth`) phải khai báo trong `AuthorizationMatrixIT`.
   - Giáo viên chỉ truy cập học viên được phân công; học viên chỉ truy cập dữ liệu của chính mình.
   - Mật khẩu băm bằng BCrypt; không commit secret lên Git (CI kiểm bằng `gitleaks`).
   - Dữ liệu thời gian lưu dạng **UTC**, hiển thị theo múi giờ người dùng; giao diện mặc định tiếng Việt.

---

## 3. Xác thực & Lưu ý tích hợp API (Web / Flutter)

- **Base URL local**: `http://localhost:8080/api/v1`
- **OpenAPI / Swagger** *(profile `local`)*:
  - Swagger UI: `http://localhost:8080/swagger-ui.html`
  - OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- **Access Token**: Stateless JWT HS256, gửi qua header `Authorization: Bearer <accessToken>`. Khi hết hạn, backend trả `401` dạng Problem Details với `"code": "TOKEN_EXPIRED"`.
- **Refresh Token**: Hiện được trả qua cookie `refresh_token` (`HttpOnly`, `Secure`, `SameSite=Strict`, `Path=/api/v1/auth`) tại `POST /api/v1/auth/login`, `/refresh`, `/logout`.
  - *Lưu ý cho Flutter*: Khi phát triển local qua HTTP (`http://10.0.2.2:8080` trên Android Emulator), cookie có cờ `Secure` sẽ bị cookie jar tiêu chuẩn bỏ qua nếu không xử lý riêng ở client hoặc bổ sung cơ chế truyền refresh token cho mobile.
- **Tài khoản demo** *(profile `local,demo-seed`, mật khẩu `Demo@1234`)*:
  - `admin@demo.local`
  - `teacher1@demo.local`, `teacher2@demo.local`
  - `student1@demo.local` … `student5@demo.local`

---

## 4. Danh mục tài liệu kỹ thuật được giữ lại

| Tính năng | Spec nghiệp vụ | Mô hình dữ liệu | API Contract | Hướng dẫn kiểm thử nhanh |
|---|---|---|---|---|
| **001 — Nền tảng cốt lõi 1-1** | [spec.md](../specs/001-personalized-english-tutoring/spec.md) | [data-model.md](../specs/001-personalized-english-tutoring/data-model.md) | [rest-api.md](../specs/001-personalized-english-tutoring/contracts/rest-api.md), [events-and-ports.md](../specs/001-personalized-english-tutoring/contracts/events-and-ports.md) | [quickstart.md](../specs/001-personalized-english-tutoring/quickstart.md) |
| **002 — Tự đăng ký & Test đầu vào** | [spec.md](../specs/002-self-signup-placement-test/spec.md) | [data-model.md](../specs/002-self-signup-placement-test/data-model.md) | [rest-api.md](../specs/002-self-signup-placement-test/contracts/rest-api.md), [events-and-ports.md](../specs/002-self-signup-placement-test/contracts/events-and-ports.md) | [quickstart.md](../specs/002-self-signup-placement-test/quickstart.md) |
| **003 — Lộ trình học theo luật** | [spec.md](../specs/003-rule-based-learning-path/spec.md) | [data-model.md](../specs/003-rule-based-learning-path/data-model.md) | [rest-api.md](../specs/003-rule-based-learning-path/contracts/rest-api.md) | [quickstart.md](../specs/003-rule-based-learning-path/quickstart.md) |

Tài liệu chi tiết từng phần khác:
- Backend: [backend/README.md](../backend/README.md)
- Frontend: [frontend/README.md](../frontend/README.md)
- Triển khai: [deploy/README.md](../deploy/README.md)
- Thử tải k6: [perf/README.md](../perf/README.md)
