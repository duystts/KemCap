# Implementation Plan: Sinh bản nháp lộ trình học theo luật từ kết quả test đầu vào

**Branch**: `feat/003-rule-based-learning-path` | **Date**: 2026-11-30 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/003-rule-based-learning-path/spec.md`

## Summary

Khi một lượt test đầu vào chấm xong, module `learning` đọc kết quả chẩn đoán đã lưu (002), chạy bộ sinh **thuần, theo luật** để ra cây chặng → mục, rồi lưu thành lộ trình trạng thái `DRAFT` trong chính bảng `learning_path` của 001. Giáo viên phụ trách/giáo vụ xem (kèm bản chụp chẩn đoán), sửa, duyệt (`DRAFT → ACTIVE`, lộ trình cũ → `ARCHIVED`), bỏ hoặc sinh lại. Thông báo dùng `DispatchService` sẵn có. FE tái dùng trình sửa lộ trình bằng cách tách phần lưu ra prop. Chi tiết quyết định: [research.md](research.md).

## Technical Context

**Language/Version**: Java 21, TypeScript ~5.9 (như 001/002)

**Primary Dependencies**: Spring Boot 4.1.1 + Spring Modulith 2.1.1, Spring Data JPA, Flyway, Thymeleaf mail (có sẵn). Không thêm phụ thuộc mới ở BE lẫn FE.

**Storage**: PostgreSQL 16; một migration mới `V202611301000__learning_path_draft.sql` (ALTER `learning_path`, index mới). Không sửa migration cũ.

**Testing**: JUnit 5 (unit bảng ca cho bộ sinh), Testcontainers PostgreSQL (`ApiTestSupport`), `@RecordApplicationEvents`, `AuthorizationMatrixIT`, `ModularityTests`; Vitest + MSW; Playwright mở rộng `self-signup-placement.spec.ts`.

**Target Platform**: VPS 4 GB (`deploy/`), trình duyệt desktop/mobile.

**Project Type**: Web application (backend REST + frontend SPA).

**Performance Goals**: nháp có trong ≤ 1 phút sau khi kết quả chấm xong (SC-P01; thực tế < 1 s, listener async sau commit); không làm chậm nộp bài (SC-S04 của 002 giữ nguyên).

**Constraints**: không AI, không dịch vụ ngoài (FR-P08); tất định; học viên không thấy nháp (404); hạn 2026-12-10 → phạm vi tối thiểu.

**Scale/Scope**: 1 migration, ~10 lớp BE mới/sửa trong `learning` + 2 handler `notification` + 2 template email; FE: 1 panel mới, sửa trình sửa lộ trình, trang hồ sơ, danh sách học viên, trang lộ trình học viên.

## Constitution Check

*GATE: kiểm trước Phase 0, kiểm lại sau Phase 1.*

| Nguyên tắc | Đánh giá | Kết quả |
|---|---|---|
| I. Modular Monolith | Mọi code mới trong `learning` (path + đọc kết quả test cùng module). Notification nhận event `LearningEvents.*` (public API). Event mang `teacherId` nên notification không cần gọi catalog. Learning dùng `EnrollmentApi` (public, đã có). Không SPI mới. | PASS |
| II. Provider-Agnostic | Không dịch vụ ngoài mới; email qua port sẵn có. Không dùng AI. | PASS |
| III. Free-First & YAGNI | Không hạ tầng mới, không phụ thuộc mới. Bỏ kênh "chỉ in-app" (OQ-7) để giảm phạm vi. Không mẫu lộ trình (GĐ2). | PASS |
| IV. Kiểm thử trọng yếu | Bộ sinh là logic trọng yếu → unit test bảng ca viết trước (≥ 8 ca). IT Testcontainers cho kích hoạt, idempotency, duyệt/lưu trữ (unique index), quyền. | PASS |
| V. Bảo mật & dữ liệu cá nhân | Quyền kiểm ở BE (`@PreAuthorize` + `PathDraftAccess`), 404 cho người không có quyền. Snapshot không chứa đáp án. Ẩn danh hóa: `deleteByStudent` đã xóa mọi trạng thái; thông báo có `aboutStudentId`. Schema qua Flyway, migration mới. | PASS |
| Governance | Sửa schema dùng chung `learning_path` → cần leader review khi mở PR (ghi vào mô tả PR). | Ghi chú |

Sau Phase 1: không đổi, PASS.

## Project Structure

### Documentation (this feature)

```text
specs/003-rule-based-learning-path/
├── spec.md
├── plan.md            # file này
├── research.md        # R-01…R-11
├── data-model.md
├── quickstart.md
├── contracts/rest-api.md
├── checklists/requirements.md
└── aidlc/             # state, audit, reverse-engineering, stories, (nfr, units, task-map)
```

### Source Code (repository root)

```text
backend/src/main/java/com/englishplatform/
├── learning/LearningEvents.java                         # + PathDraftReady, LearningPathApproved
├── learning/internal/path/
│   ├── LearningPath.java                                 # + DRAFT, source*, approve(), archive()
│   ├── LearningPathRepository.java                       # + query nháp/archived
│   ├── LearningPathService.java                          # revisions chặn nháp; archived()
│   └── draft/
│       ├── DiagnosisSnapshot.java                        # record + JSON
│       ├── PathDraftGenerator.java                       # hàm thuần
│       ├── PathDraftProperties.java
│       ├── PathDraftAccess.java                          # guard 404
│       ├── PathDraftService.java                         # generateFromAttempt, regenerate, update, approve, discard, list
│       └── PathDraftListener.java                        # TestAttemptCompleted(PLACEMENT)
├── learning/internal/test/delivery/PlacementDiagnosisReader.java  # đọc kết quả đã lưu
├── learning/internal/test/scoring/Diagnosis.java         # tách comparator chủ đề dùng chung
├── learning/internal/web/PathDraftController.java (+ LearningPathController: archived)
├── notification/internal/LearningNotificationListener.java  # + 2 handler
├── shared/web/ErrorCode.java                             # + 3 mã
backend/src/main/resources/
├── db/migration/V202611301000__learning_path_draft.sql
├── templates/(mail)/path-draft-ready.html, learning-path-approved.html
└── application.yml                                      # app.learning.path-draft.*

frontend/src/
├── lib/api/learning.ts                                  # + API nháp/archived
├── mocks/handlers/learning.ts                           # + MSW
├── features/learning/path/LearningPathEditor.tsx        # tách onSave/askReason
├── features/learning/path/draft/PathDraftPanel.tsx      # + DiagnosisSummary
├── features/learning/path/ArchivedPaths.tsx
├── features/learning/path/StudentLearningPathPage.tsx   # nguồn + archived
├── features/catalog/profiles/StudentProfilePage.tsx     # tab path hiện panel
└── features/catalog/profiles/StudentsListPage.tsx       # nhãn chờ duyệt
```

**Structure Decision**: Web application có sẵn (`backend/` + `frontend/`); toàn bộ phần BE nằm trong module `learning`, thêm handler ở `notification`.

## Complexity Tracking

Không có vi phạm constitution cần biện minh.
