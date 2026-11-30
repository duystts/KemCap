# Build & Test Report — U1 — 003 Lộ trình theo luật từ test đầu vào

- **Ngày (UTC)**: 2026-11-30 (chạy khoảng 17:25–17:48 UTC; giờ VN 2026-12-01)
- **Unit**: U1 (nền tảng: cấu hình, migration, entity/repo, snapshot chẩn đoán, quyền, GET path-draft, FE API + MSW)
- **Tasks trong phạm vi**: T001–T016 — hoàn thành: 16/16 (đều `[x]` trong `tasks.md`)
- **Môi trường**: Windows 11, nhánh `feat/003-rule-based-learning-path`, cây làm việc chính (chưa commit). JDK 21.0.12 (`JAVA_HOME="/c/Program Files/Java/jdk-21.0.12"`), Docker 29.8.2 (Testcontainers PostgreSQL). 3 test notification hỏng không liên quan của 001 T149 nằm trong `stash@{0}`, không có trong lần chạy này.

## 1. Build

| Thành phần | Lệnh | Kết quả | Ghi chú |
|------------|------|---------|---------|
| Backend | `cd backend && ./mvnw -B verify` | PASS — `BUILD SUCCESS`, tổng 17:21 phút | Gồm compile, surefire, failsafe; exit 0 |
| Backend format | `cd backend && ./mvnw -B -q spotless:check` | PASS (exit 0, không có vi phạm) | Spotless 3.10.4, googleJavaFormat + removeUnusedImports. Plugin không gắn vào phase nên `verify` không tự chạy, phải chạy riêng |
| Frontend lint | `cd frontend && npm run lint` (`oxlint src`) | PASS (exit 0) — 0 lỗi, 17 cảnh báo | Cả 17 cảnh báo nằm ở file ngoài U1 (`react(purity)`, `set-state-in-effect`, `only-export-components`) |
| Frontend format | `npx prettier --check src/lib/api/learning.ts src/mocks/handlers/learning.ts src/components/useApiErrorToast.ts src/components/useApiErrorToast.test.ts src/lib/api/pathDraft.test.ts` | PASS — "All matched files use Prettier code style!" | Chỉ 5 file FE mà U1 sửa |
| Frontend build | `cd frontend && npm run build` (`tsc -b && vite build`) | PASS (exit 0), "built in 3.39s" | Cảnh báo có sẵn từ trước: chunk > 500 kB (`ClassroomPage` 650 kB) |

## 2. Test

| Bộ test | Lệnh | Pass / Fail / Skip | Ghi chú |
|---------|------|--------------------|---------|
| Backend unit (surefire) | `./mvnw -B verify` | 427 / 0 / 0 | Có `ModularityTests` 3/0/0, `LearningPathDraftTest` 3/0/0, `DiagnosisTest` (các nhóm lồng nhau) 24/0/0. Stack trace trong log là exception do test cố ý gây ra rồi log lại, không có test nào lỗi |
| Backend IT (failsafe, Testcontainers) | `./mvnw -B verify` | 363 / 0 / 0 | Có `PathDraftFoundationIT` 5/0/0 (migration + index, quyền GET path-draft, nháp ẩn khỏi revisions/active, reader snapshot không chứa đáp án, attempt không tồn tại) và `AuthorizationMatrixIT` 7/0/0 (có dòng `GET /api/v1/students/{studentId}/path-draft` → ok(A,T), notFound(OT,S,OS)) |
| Frontend unit (vitest), lần 1 | `npx vitest run` (chạy song song với `mvnw verify`) | 360 / 2 / 0 (57 file, 2 file lỗi) | Hai test lỗi vì `Test timed out in 5000ms`, trong đó có `AttemptPage.test.tsx:84` ("hiện đồng hồ, lưới số câu…"). Máy đang chịu tải nặng do maven chạy cùng lúc. Output bị cắt nên không xác định được test lỗi thứ hai |
| Frontend unit (vitest), lần 2 | `npx vitest run` (chạy một mình) | 362 / 0 / 0 (57/57 file) | Exit 0. Lỗi ở lần 1 là timeout do tải máy, không phải do U1 |
| FE test riêng của U1 | `npx vitest run src/lib/api/pathDraft.test.ts src/components/useApiErrorToast.test.ts` | 33 / 0 / 0 | |
| E2E Playwright `self-signup-placement` | — | NOT RUN | Ngoài phạm vi lệnh được giao cho U1. Luồng nháp đầy đủ thuộc U2+ |
| Kiểm tay quickstart (SC-P03) | — | NOT RUN | Cần sinh nháp (U2) và UI (U3+), U1 chưa có |

## 3. Review độc lập (theo constitution)

| Nguyên tắc | Kết quả (Đạt / Vi phạm / N/A) | Bằng chứng (file:dòng) |
|------------|-------------------------------|------------------------|
| I. Modular Monolith | Đạt | `ModularityTests` 3/0/0. `PathDraftAccess.java:3-5` chỉ dùng API công khai `catalog.EnrollmentApi` và `identity.UserDirectory`; event mới nằm ở `learning/LearningEvents.java` (package gốc) |
| II. Provider-Agnostic | N/A | U1 không thêm dịch vụ bên ngoài |
| III. Free-First & YAGNI | Đạt | Không thêm hạ tầng mới; nháp dùng chung bảng `learning_path` (`V202611301000__learning_path_draft.sql`) |
| IV. Kiểm thử nghiệp vụ trọng yếu | Đạt | Phân quyền có IT trên PostgreSQL thật qua Testcontainers: `PathDraftFoundationIT.java:104` và `AuthorizationMatrixIT.java:968` |
| V. Bảo mật & Dữ liệu cá nhân | Đạt | Migration mới, không sửa V6 (`V202611301000__learning_path_draft.sql:1-2`). Quyền được kiểm ở backend (`PathDraftAccess.java:29-37`); học viên và GV không phụ trách nhận 404. Snapshot không chứa đáp án (`PathDraftFoundationIT.java:179`) |

## 4. Phát hiện

| # | Mức độ | Mô tả | File | Đề xuất |
|---|--------|-------|------|---------|
| 1 | Thấp | Theo T012, endpoint phải có `@PreAuthorize hasAnyRole('ADMIN','TEACHER')`, nhưng code dùng `isAuthenticated()`, còn kiểm vai trò do `PathDraftAccess` làm. Lý do (đã ghi trong Javadoc): `hasAnyRole` sẽ trả 403 cho học viên, làm lộ việc bản nháp có tồn tại, trái FR-P10/OQ-8. Ma trận quyền xác nhận học viên nhận 404 | `backend/.../learning/internal/web/PathDraftController.java:71` | Sửa câu chữ của T012 trong `tasks.md` cho khớp code (hành vi đúng spec, không cần sửa code) |
| 2 | Thông tin | `spotless:check` không gắn vào phase `verify`, nên lỗi format Java không làm `verify` hay CI đỏ trừ khi chạy riêng | `backend/pom.xml:208-218` | Cân nhắc thêm `<execution><goals><goal>check</goal></goals></execution>` hoặc thêm một bước CI riêng |
| 3 | Thông tin | Khi chạy song song với maven, vitest bị timeout 5s (`AttemptPage.test.tsx:84`). Chạy riêng thì xanh | `frontend/src/features/tests/taking/AttemptPage.test.tsx` | Không phải do U1. Nếu CI chạy song song thì có thể cần tăng `testTimeout` |
| 4 | Thông tin | `PathDraftService.java` đã có trong U1 (controller gọi `state`), dù không được nêu riêng ở T001–T016 | `backend/.../learning/internal/path/draft/PathDraftService.java` | Không cần làm gì. U2 (T021) mở rộng service này |

## 5. Verdict

**PASS_WITH_NOTES**: backend verify xanh (unit 427/0/0, IT 363/0/0, Modularity, AuthorizationMatrixIT, PathDraftFoundationIT), spotless sạch; FE lint 0 lỗi, prettier sạch, vitest 362/362 khi chạy riêng, build xanh. Ghi chú: T012 dùng `isAuthenticated()` có chủ đích, khác câu chữ trong task.
