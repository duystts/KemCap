# Build & Test Report — U2 — 003 Lộ trình theo luật từ test đầu vào

- **Ngày (UTC)**: 2026-11-30 (backend chạy 18:22:24–18:38:24 UTC; giờ VN 2026-12-01)
- **Unit**: U2 (bộ sinh nháp + tự sinh: `PathDraftGenerator`, `PathDraftProperties`, `PathDraftService.generateFromAttempt`, `PathDraftListener`, handler `PathDraftReady` + template email)
- **Tasks trong phạm vi**: T017–T026 — hoàn thành: 10/10 (đều `[x]` trong `tasks.md`)
- **Môi trường**: Windows 11, 8 GB RAM, nhánh `feat/003-rule-based-learning-path`, cây làm việc chưa commit. JDK 21.0.12 (`JAVA_HOME="/c/Program Files/Java/jdk-21.0.12"`), Docker Desktop (Testcontainers PostgreSQL 16). Trước khi chạy có một tiến trình `mvn -B verify` cũ, mồ côi (tiến trình cha đã chết, bắt đầu 01:13 giờ VN), đang giữ khoảng 800 MB RAM và 3 container Postgres. Tôi đã dừng nó (`taskkill /T`), chờ Ryuk dọn container rồi mới chạy. Các lệnh được chạy tuần tự, không chạy song song với vitest.

## 1. Build

| Thành phần | Lệnh | Kết quả | Ghi chú |
|------------|------|---------|---------|
| Backend | `cd backend && ./mvnw -B verify` | PASS: `BUILD SUCCESS`, `Total time: 15:49 min`, exit 0 | Gồm compile, surefire và failsafe. Chạy một lần là xong, không bị ngắt vì RAM, nên không cần thử lại với `MAVEN_OPTS`/`-DforkCount=1` |
| Backend format | `cd backend && ./mvnw -B -q spotless:check` | PASS (exit 0, không có output) | Spotless không gắn vào phase `verify`, phải chạy riêng (đã ghi ở build-test-U1 #2) |

## 2. Test

| Bộ test | Lệnh | Pass / Fail / Skip | Ghi chú |
|---------|------|--------------------|---------|
| Backend unit (surefire) | `./mvnw -B verify` | 454 / 0 / 0 (Errors 0) | Tăng từ 427 ở U1 lên 454. Trong đó: `PathDraftGeneratorTest` 11/0/0 (T017, SC-P02 cần ≥ 10 ca), `PathDraftPropertiesTest` 9/0/0 (T018), `LearningNotificationListenerTest` 21/0/0 (T026), `LearningPathDraftTest` 3/0/0, `ModularityTests` 3/0/0, `DiagnosisTest` (các lớp lồng nhau) 2+11+2+5+6 = 26/0/0 |
| Backend IT (failsafe, Testcontainers) | `./mvnw -B verify` | 369 / 0 / 0 (Errors 0) | Tăng từ 363 ở U1 lên 369. Trong đó: `PathDraftGenerationIT` 6/0/0 (T025), `PathDraftFoundationIT` 5/0/0, `AttemptSubmitQueryCountIT` 1/0/0 (T024), `GradingIT` 6/0/0, `AuthorizationMatrixIT` 7/0/0 |
| Phủ ca T025 | (đọc `PathDraftGenerationIT.java`) | — | 6 phương thức phủ đủ (a)–(h): (a) ở `:59`; (g) cũng nằm trong `:59`, với học viên GET path-draft → 404 ở `:110-111`; (b) và (f) gộp ở `:123`; (c) ở `:153`; (d) cùng OQ-9 ở `:186`; (e) ở `:241`; (h) ở `:262` |
| Kiểm tay quickstart, k6 PERF-01 | — | NOT RUN | Không có trong lệnh được giao. Thuộc B4/U5 |

## 3. Review độc lập (theo constitution)

| Nguyên tắc | Kết quả (Đạt / Vi phạm / N/A) | Bằng chứng (file:dòng) |
|------------|-------------------------------|------------------------|
| I. Modular Monolith | Đạt | `ModularityTests` 3/0/0. `PathDraftListener.java:3` chỉ nghe `learning.LearningEvents.TestAttemptCompleted` (package gốc). `notification` nhận `LearningEvents.PathDraftReady` qua event (`LearningNotificationListener.java:259`), không truy cập trực tiếp entity hay repo của `learning` |
| II. Provider-Agnostic | Đạt | Email đi qua `DispatchService.notify` (port có sẵn) và template `templates/email/path-draft-ready.html`. Bộ sinh là hàm thuần, không gọi dịch vụ ngoài và không dùng AI |
| III. Free-First & YAGNI | Đạt | Không thêm hạ tầng mới. Dùng Spring application event với `@ApplicationModuleListener` (`PathDraftListener.java:30`). Cấu hình nằm ở `application.yml:110-113` |
| IV. Kiểm thử nghiệp vụ trọng yếu | Đạt | Luật sinh có unit test dạng bảng ca (11 ca). Tự sinh, idempotent, OQ-9, ẩn danh và quyền 404 có IT trên PostgreSQL thật (`PathDraftGenerationIT`). Đếm SQL không bị listener làm nhiễu (`AttemptSubmitQueryCountIT` xanh) |
| V. Bảo mật & Dữ liệu cá nhân | Đạt | Bỏ qua học viên đã ẩn danh (`PathDraftService.java:100`). Ẩn danh thì nháp bị xóa và không sinh lại (`PathDraftGenerationIT.java:262`). Học viên nhận 404 với nháp (`:110-111`). `PathDraftProperties` có `@Validated` (`PathDraftProperties.java:21-22`). U2 không thêm migration |

## 4. Phát hiện

| # | Mức độ | Mô tả | File | Đề xuất |
|---|--------|-------|------|---------|
| 1 | Thông tin | Trước lần chạy có một `mvn -B verify` mồ côi trong cùng repo, không rõ do ai khởi chạy, chiếm RAM và container. Tôi đã dừng nó. Kết quả của lần chạy đó không quan sát được và không dùng trong báo cáo này | — | Agent nào chạy maven ở chế độ nền thì cần dừng tiến trình khi bị hủy hoặc hết thời gian |
| 2 | Thông tin | T025 liệt kê 8 ca (a)–(h), IT có 6 phương thức vì (b)+(f) gộp lại và (g) nằm trong (a). Vẫn phủ đủ | `backend/src/test/java/com/englishplatform/learning/PathDraftGenerationIT.java` | Không cần làm gì |
| 3 | Thông tin | `spotless:check` vẫn không chạy trong `verify` (như U1 #2) | `backend/pom.xml` | Như đề xuất ở build-test-U1 |

## 5. Verdict

**PASS**: `./mvnw -B verify` xanh (surefire 454/0/0, failsafe 369/0/0, gồm ModularityTests, AuthorizationMatrixIT, PathDraftFoundationIT, PathDraftGenerationIT, AttemptSubmitQueryCountIT, GradingIT) và `spotless:check` sạch.
