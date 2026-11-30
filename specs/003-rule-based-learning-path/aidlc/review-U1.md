# Review độc lập — U1 (T001–T016), feature 003

**Ngày**: 2026-12-01 · **Người review**: reviewer AI-DLC độc lập (chỉ đọc code, không chạy build/test)
**Phạm vi**: thay đổi chưa commit trên nhánh `feat/003-rule-based-learning-path` — migration
`V202611301000__learning_path_draft.sql`, `learning/internal/path/draft/*`, `PlacementDiagnosisReader`,
`PathDraftController`, các file sửa (`LearningPath`, `LearningPathRepository`, `LearningPathService`,
`TestAttemptRepository`, `Diagnosis`, `LearningPathController`, `LearningEvents`, `ErrorCode`, `application.yml`,
`AuthorizationMatrixIT`), test `PathDraftFoundationIT`, `LearningPathDraftTest`; FE `lib/api/learning.ts`,
`mocks/handlers/learning.ts`, `components/useApiErrorToast.ts`, `lib/api/pathDraft.test.ts`.
**Đối chiếu**: constitution 1.1.0, spec.md, aidlc/stories.md (S-X.1), aidlc/nfr.md, data-model.md,
contracts/rest-api.md, research.md, tasks.md.

Lưu ý: reviewer không có công cụ chạy lệnh nên **không xác nhận** được `./mvnw verify`, `ModularityTests`,
`npm run lint/test/build` xanh; đánh giá dựa trên đọc code. DoD của gate U1 (audit 2026-12-01T00:15Z) cần
bằng chứng chạy test trước khi đánh dấu "verified".

## Review

### Constitution

| Nguyên tắc | Kết quả | Ghi chú |
|---|---|---|
| I. Ranh giới module | Đạt | Code mới đều trong `learning`; chỉ dùng public API `catalog.EnrollmentApi`, `identity.UserDirectory`/`Role`. Event mới (`PathDraftReady`, `LearningPathApproved`) ở package gốc `learning`. Có chu trình package nội bộ module (F5), không vi phạm Modulith. |
| II. Provider-agnostic | Không áp dụng | Không có dịch vụ ngoài. |
| III. YAGNI / không hạ tầng mới | Đạt | Không thêm phụ thuộc, không hạ tầng. `PathDraftService.state()` là phần cần cho GET của U1, không phải tính năng ngoài spec. |
| IV. Test | Đạt (có ghi chú) | IT dùng `AttemptTestSupport → … ApiTestSupport` (Testcontainers PostgreSQL). Unit `LearningPathDraftTest` cho vòng đời. Thiếu ca hòa tỷ lệ của NFR-TEST-03 (F3). |
| V. Phân quyền BE | Đạt | GET path-draft: `isAuthenticated()` + `PathDraftAccess.require` ở service (BE kiểm, không dựa FE). Ma trận `AuthorizationMatrixIT:968` có dòng mới. |
| V. Dữ liệu cá nhân | Đạt | Snapshot chỉ có số liệu tổng hợp + từ đánh dấu; xóa theo `deleteByStudent` sẵn có (mọi trạng thái). Không log dữ liệu cá nhân. |
| V. Migration | Đạt | Migration mới, không sửa V6; tên ràng buộc `learning_path_status_check` đúng tên Postgres tự đặt cho CHECK cột ở V6 (`V6__learning_profile.sql:44`). |

### Tiêu chí task T001–T016

- T001 cấu hình: có khối `app.learning.path-draft` (`application.yml:110-113`); chưa có binding/validate (đúng kế hoạch — T019 thuộc U2), xem F7.
- T002 migration: đủ cột, CHECK `source`, CHECK PLACEMENT, `created_by` bỏ NOT NULL, unique partial index. Đạt.
- T003 `DiagnosisSnapshot`: đúng trường data-model, danh sách null → rỗng, không có trường đề/đáp án. Đạt.
- T004 `LearningPath`: `Status.DRAFT`, `Source`, các cột mới, `draftFromPlacement`, `approve` (chỉ DRAFT), `archive` (chỉ ACTIVE), `apply()` giữ nguyên. Đạt.
- T005 repository: `findByStudentIdAndStatusOrderByArchivedAtDesc`, `findDraftsOf`, `findAllDrafts`. Đạt (lưu ý F8 cho U3).
- T006 `revisions()` lọc DRAFT → 404; `archived()` dùng `requireRead`. Đạt.
- T007 `Diagnosis.TOPIC_ORDER` public, `topics()` dùng chung. Đạt.
- T008 reader: 5 câu SQL cố định (findById, skill, knowledge, topic join `TestTopic`, unknown word distinct), sắp chủ đề bằng `TOPIC_ORDER`, kỹ năng thiếu → `notAssessed` theo enum. Đạt, trừ điểm "chưa hủy" (F2).
- T009 `ErrorCode`: 3 mã đúng HTTP và thông điệp contract. Đạt.
- T010 event + cập nhật `002/contracts/events-and-ports.md:68-69`. Đạt.
- T011 `PathDraftAccess`: ADMIN hoặc TEACHER `isAssigned`, còn lại 404; thêm kiểm "là học viên"; `requireWrite` thêm `requireNotAnonymized`. Đạt.
- T012 controller: lệch annotation (F1), DTO đúng contract.
- T013 `PathDto` thêm 5 trường nguồn. Đạt.
- T014 IT: phủ migration, 200/404 theo vai trò, revisions nháp → 404, GET learning-path của học viên khi chỉ có nháp → 404, unique một nháp, reader, không lộ khóa đáp án ở cả JSON API lẫn cột JSONB. Đạt.
- T015/T016 FE: type + 7 hàm + 3 thông điệp lỗi; MSW đủ 7 endpoint, nháp mẫu 3 chặng, nhánh 404/409/422/400; Vitest `pathDraft.test.ts` phủ các nhánh. Đạt.

### Đánh giá các điểm lệch developer tự báo

1. **GET path-draft dùng `isAuthenticated()` + guard thay vì `hasAnyRole('ADMIN','TEACHER')`** — chấp nhận, và đúng hơn
   T012 theo NFR-SEC-01 / contracts ("người khác → 404, không 403, không lộ tồn tại"); với `hasAnyRole`, học viên
   chính chủ sẽ nhận 403 trái S-X.1 #1 và SC-P04. Phân quyền vẫn ở BE (constitution V) vì `PathDraftAccess.require`
   chạy trước mọi truy vấn và mặc định từ chối. Cần sửa văn bản T012 cho khớp và áp cùng mẫu cho các endpoint U3 (F1).
2. **Thêm `PathDraftService.state()` ở U1** — chấp nhận. T012 cần một điểm vào service cho GET; đặt quyền trong
   service (không ở controller) đúng mẫu `LearningPathService`. Không mở rộng phạm vi spec.
3. **M-5 "lượt chưa hủy" không lọc được** — chấp nhận về kỹ thuật: `AttemptStatus` chỉ có `IN_PROGRESS`,
   `AWAITING_GRADING`, `COMPLETED` (`AttemptStatus.java:7-11`), 002 không có thao tác hủy lượt làm (chỉ hủy lần giao
   khi **chưa** có lượt), nên điều kiện "chưa hủy" là rỗng. Nhưng spec/research/tasks vẫn nhắc "lượt hủy"
   (spec.md:27, research.md:31, tasks.md T040) — cần ghi quyết định để U3 không viết test cho trạng thái không tồn tại (F2).

## Findings

### F1 — minor — Văn bản task/contract chưa khớp quyết định `isAuthenticated()` cho endpoint bản nháp
- **Bằng chứng**: `backend/src/main/java/com/englishplatform/learning/internal/web/PathDraftController.java:71`
  (`@PreAuthorize("isAuthenticated()")`) so với `specs/003-rule-based-learning-path/tasks.md:31` (T012 ghi
  `hasAnyRole('ADMIN','TEACHER')`) và `aidlc/nfr.md:58` (SEC-01 ghi `@PreAuthorize("hasAnyRole('ADMIN','TEACHER')")`).
- **Mô tả**: code đúng ý NFR-SEC-01 (404 cho học viên), nhưng tài liệu thiết kế mâu thuẫn chính nó. Nếu U3 làm theo
  văn bản cho POST/PUT/approve/DELETE, học viên chính chủ sẽ nhận 403 (lộ tồn tại, sai ma trận S-X.1 #5/SC-P04).
- **Đề xuất**: sửa T012 và NFR Design SEC-01: "endpoint theo học viên/bản nháp dùng `isAuthenticated()` +
  `PathDraftAccess` (mặc định từ chối → 404); riêng `GET /path-drafts` dùng `hasAnyRole('ADMIN','TEACHER')`". Ghi
  vào audit như một quyết định U1. Với `PUT/approve/DELETE /path-drafts/{pathId}`, thứ tự nên là: tìm DRAFT theo id
  (không có → 404) → `PathDraftAccess` (→ 404) → version.

### F2 — minor — M-5 "chưa hủy" là điều kiện rỗng nhưng tài liệu chưa ghi
- **Bằng chứng**: `backend/src/main/java/com/englishplatform/learning/internal/test/delivery/TestAttemptRepository.java:54-62`
  (chỉ lọc `PLACEMENT` + `COMPLETED`); `specs/003-rule-based-learning-path/spec.md:27`; `research.md:31`;
  `tasks.md:103` (T040 "chỉ AWAITING_GRADING hoặc lượt hủy → 422").
- **Mô tả**: hành vi code đúng với mô hình dữ liệu hiện tại; rủi ro là U3 viết test cho "lượt hủy" không dựng được,
  hoặc ai đó thêm trạng thái hủy sau này mà quên query này.
- **Đề xuất**: thêm ghi chú vào research.md (R-xx/M-5) và Javadoc `findCompletedPlacements`: "002 không có trạng thái
  hủy lượt; nếu sau này thêm, phải loại ở đây". Sửa T040 bỏ "hoặc lượt hủy".

### F3 — minor — Chưa có kiểm chứng NFR-TEST-03 ở ca hòa tỷ lệ
- **Bằng chứng**: `backend/src/test/java/com/englishplatform/learning/PathDraftFoundationIT.java:201-242` chỉ dùng
  3/3 và 1/2 (không hòa); `aidlc/nfr.md:38` và `:65` yêu cầu "kể cả ca hòa tỷ lệ", "IT: dữ liệu hòa tỷ lệ, so thứ tự
  reader với `Diagnosis.evaluate`".
- **Mô tả**: rủi ro thực tế thấp vì reader và `Diagnosis` dùng chung `Diagnosis.TOPIC_ORDER`
  (`Diagnosis.java:43-47`, `PlacementDiagnosisReader.java:135`), nhưng NFR Must chưa có bằng chứng.
- **Đề xuất**: thêm vào IT các dòng `test_attempt_topic` hòa tỷ lệ (vd 1/2, 2/4, 2/4 với topicId khác nhau) và khẳng
  định thứ tự reader bằng thứ tự `scores.stream().sorted(Diagnosis.TOPIC_ORDER)` / hoặc một unit test trên
  `TOPIC_ORDER` với 1/2 vs 2/4 (wrong lớn hơn đứng trước) và cùng wrong/total (topicId).

### F4 — minor — PUT lộ trình 001 lên id bản nháp trả 409 thay vì 404 như revisions
- **Bằng chứng**: `backend/src/main/java/com/englishplatform/learning/internal/path/LearningPathService.java:74-85`
  (tìm theo id mọi trạng thái, rồi version → 409 `CONCURRENT_MODIFICATION`, rồi trạng thái → 409
  `INVALID_STATE_TRANSITION`); `LearningPathService.java:102-106` (revisions lọc DRAFT → 404);
  `PathDraftFoundationIT.java:164-168` khẳng định 409.
- **Mô tả**: không lộ dữ liệu (học viên bị `hasAnyRole` chặn 403 cho mọi id; GV khác nhận 404 từ guard), nhưng cách
  ly nháp khỏi đường 001 không nhất quán với NFR-REL-05 ("nháp không lọt vào đường 001", revisions → 404). GV phụ trách
  nhận "dữ liệu vừa bị người khác thay đổi" gây hiểu nhầm.
- **Đề xuất**: trong `update`, lọc `p.getStatus() != DRAFT` ngay sau `findById` như `revisions()` → 404; đổi khẳng định
  ở IT thành `isNotFound()`.

### F5 — minor — Chu trình phụ thuộc package nội bộ `learning`
- **Bằng chứng**: `learning/internal/path/LearningPath.java:3` import `path.draft.DiagnosisSnapshot`, trong khi
  `path/draft/PathDraftService.java:3-4` import `path.*`; `test/delivery/PlacementDiagnosisReader.java:3` import
  `path.draft.DiagnosisSnapshot`, trong khi `path/draft/PathDraftService.java:5-6` import `test.delivery.*`.
- **Mô tả**: không vi phạm constitution I (cùng module, Modulith không kiểm package con), nhưng tạo hai vòng
  `path ↔ path.draft` và `path.draft ↔ test.delivery`, làm khó tách module sau này (lý do của nguyên tắc I).
- **Đề xuất**: chuyển `DiagnosisSnapshot` sang package trung lập (vd `learning.internal.path` hoặc
  `learning.internal.diagnosis`) để `test.delivery` và `path` chỉ phụ thuộc một chiều; hoặc chấp nhận và ghi vào plan.
  Không chặn U1.

### F6 — info — So sánh `BigDecimal` trong snapshot nhạy với scale
- **Bằng chứng**: `learning/internal/path/draft/DiagnosisSnapshot.java:45-47` (record `equals` dùng
  `BigDecimal.equals`); `PathDraftFoundationIT.java:138` khẳng định bằng nhau sau vòng JSONB.
- **Mô tả**: hiện đúng vì Postgres jsonb giữ scale, nhưng NFR-TEST-02 (tất định sau vòng JSON) và luật "earned/max <
  ratio" ở U2 dễ sai nếu so `equals` hoặc chia không chỉ định scale.
- **Đề xuất**: U2 — `PathDraftGenerator` so bằng nhân chéo `compareTo` (như `Diagnosis.passes`), không dùng `equals`/
  `divide` không scale.

### F7 — info — Chú thích cấu hình hứa "ngoài khoảng → không khởi động" nhưng chưa có validate
- **Bằng chứng**: `backend/src/main/resources/application.yml:108-109`; `PathDraftProperties` chưa tồn tại (T019, U2).
- **Mô tả**: chú thích đúng mục tiêu nhưng hiện chưa đúng; chấp nhận vì T019 thuộc U2.
- **Đề xuất**: bảo đảm T018/T019 làm ở U2 trước khi đóng feature (NFR-CFG-01 Must).

### F8 — info — Lưu ý cho U3 về truy vấn danh sách nháp
- **Bằng chứng**: `learning/internal/path/LearningPathRepository.java:25-32` (`p.studentId in :studentIds`);
  tiền lệ `TestAttemptRepository.java:86-90` ghi "không rỗng: người gọi thêm id giả".
- **Mô tả**: GV chưa phụ trách ai sẽ truyền tập rỗng; dự án đã từng tránh `IN ()` rỗng.
- **Đề xuất**: ở `PathDraftService.list` (T041) trả `List.of()` sớm khi tập rỗng, và thêm ca này vào T040.

### F9 — info — Kiểm đổi giáo viên (NFR-SEC-02, S-X.1 #3/#4) chưa có test
- **Bằng chứng**: `learning/internal/path/draft/PathDraftAccess.java:29-37` tính `isAssigned` mỗi request (đúng thiết
  kế); `PathDraftFoundationIT.java:103-122` không có ca đổi GV; `aidlc/nfr.md:58-59` nhắc `PathDraftAccessIT` nhưng
  tasks.md không có task tương ứng.
- **Đề xuất**: thêm ca "đổi GV → GV cũ 404, GV mới 200" vào T044 hoặc `PathDraftApprovalIT` ở U3; hoặc thêm task.

### F10 — info — MSW: `resetPathDraftMock` không reset `mockRevisions`; nội dung mục chặng 3 chưa chốt
- **Bằng chứng**: `frontend/src/mocks/handlers/learning.ts:254-259` (không xóa `mockRevisions` được ghi ở `:375`);
  `:226-230` objective kỹ năng/kiến thức ("Nâng kỹ năng Nghe từ A1 lên B1", "Đạt 3/8 điểm…") không có trong
  data-model.md.
- **Đề xuất**: reset cả `mockRevisions` cho lộ trình đã duyệt trong test; khi U2 chốt chuỗi của `PathDraftGenerator`,
  cập nhật nháp mẫu MSW cho khớp (UX-02).

## Verdict đề xuất

**PASS_WITH_NOTES** — U1 đáp ứng T001–T016 và mọi MUST của constitution (ranh giới module, migration mới, Testcontainers,
phân quyền BE trả 404, không lộ đáp án); các điểm còn lại là minor/info về đồng bộ tài liệu (F1, F2), một kiểm chứng NFR
còn thiếu (F3) và độ nhất quán 404 (F4), với điều kiện xác nhận `./mvnw verify` và lệnh FE chạy xanh trước khi đánh dấu
verified.
