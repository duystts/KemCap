# Units of Work — Sinh bản nháp lộ trình học theo luật (003)

**Nguồn**: plan.md, data-model.md, contracts/rest-api.md, research.md (R-01..R-11), aidlc/stories.md (15 story),
aidlc/nfr.md (23 NFR), aidlc/reverse-engineering.md (RE), constitution 1.1.0.
**Ngày**: 2026-11-30 · **Trạng thái**: Draft, chờ người dùng review. Hạn báo cáo cuối **2026-12-10**.

Quy ước:

- Unit nằm trong ranh giới của plan.md (Project Structure): BE `learning` (+ handler ở `notification`), FE `features/learning/path`, `features/catalog/profiles`.
- **Owner**: BE do **#1 (người dùng)** làm một mình; FE do **Claude (developer agent)** làm theo ủy quyền, người dùng review.
- **Ước lượng**: ngày-người, thô (±30%). S ≤ 1 · M 1,5–2.
- Phụ thuộc trong DAG là **cứng** (unit trước phải Done). FE (U4) chỉ phụ thuộc **hợp đồng** với U2/U3: làm trên MSW, nối API thật ở U5.
- ID NFR bỏ tiền tố `NFR-` (vd. `REL-03` = `NFR-REL-03`).

---

## Danh sách unit

| Unit | Tên | Mục tiêu (giá trị giao được) | Module / thư mục | User stories | NFR | Owner | Ước lượng |
|------|-----|------------------------------|------------------|--------------|-----|-------|-----------|
| U1 | Nền BE + walking skeleton | Schema DRAFT có mặt; `GET /students/{id}/path-draft` chạy thật qua guard: giáo vụ/GV phụ trách nhận `DraftState` (`draft = null`, `latestPlacement` từ reader), học viên/GV khác nhận 404; FE có client + MSW cho toàn bộ contract | BE migration `V202611301000__learning_path_draft.sql`; `L/path` (`LearningPath` DRAFT/source/`approve()`/`archive()`, `LearningPathRepository`, `LearningPathService.revisions` chặn nháp); `L/path/draft` (`DiagnosisSnapshot`, `PathDraftAccess`); `L/test/delivery/PlacementDiagnosisReader` + query lượt COMPLETED gần nhất; comparator dùng chung trong `Diagnosis`; `ErrorCode` +3; `LearningEvents` +2; `PathDraftController` (chỉ GET). FE `lib/api/learning.ts`, `mocks/handlers/learning.ts`, thông điệp 3 mã lỗi | S-X.1 (khung guard) | REL-05 (revisions 404), SEC-01 (dòng GET), SEC-03, TEST-03, PRIV-02 (cột), MAINT-01 | #1 (BE) · Claude (FE client/MSW) | S (1) |
| U2 | Bộ sinh + tự sinh (US1) | Lượt test đầu vào chấm xong → bản nháp đúng luật xuất hiện ≤ 1 phút; lượt mới thay nháp cũ, lượt cũ không đè; GV + giáo vụ nhận thông báo | `L/path/draft` (`PathDraftGenerator`, `PathDraftProperties`, `PathDraftService.generateFromAttempt`, `PathDraftListener`); `application.yml`; `notification/internal/LearningNotificationListener` (handler `PathDraftReady`); template `path-draft-ready.html` | S-US1.1–S-US1.6, S-US3.3 | PERF-01..03, REL-01..03, TEST-01, TEST-02, CFG-01, UX-02, SEC-04, PRIV-01, COST-01 | #1 | M (1,5) |
| U3 | API nháp: sửa, duyệt, bỏ, sinh lại (US2, US3) | GV/giáo vụ sửa nháp không lý do, duyệt (có/không lộ trình cũ), bỏ, sinh lại có xác nhận; danh sách nháp cho nhãn; lộ trình đã lưu trữ; học viên nhận thông báo khi duyệt | `L/path/draft/PathDraftService` (update, approve, discard, regenerate, list); `L/web/PathDraftController` (6 endpoint còn lại); `LearningPathController` (archived, `PathDto` thêm nguồn); handler `LearningPathApproved` + template `learning-path-approved.html`; `AuthorizationMatrixIT` | S-US2.1–S-US2.5 (BE), S-US3.1, S-US3.2, S-X.1 | REL-03..05, SEC-01, SEC-02, PRIV-01, PRIV-02, UX-03 | #1 | M (2) |
| U4 | FE nháp lộ trình | GV/giáo vụ thấy panel nháp (tóm tắt chẩn đoán + trình sửa), lưu, duyệt (hộp lý do khi đã có lộ trình), bỏ, sinh lại; nhãn "Có lộ trình chờ duyệt"; học viên thấy dòng nguồn + "Lộ trình đã lưu trữ" — chạy trên MSW | FE `features/learning/path/LearningPathEditor.tsx` (tách `onSave`/`askReason`), `draft/PathDraftPanel.tsx` + `DiagnosisSummary`, `ArchivedPaths.tsx`, `StudentLearningPathPage.tsx`, `features/catalog/profiles/StudentProfilePage.tsx`, `StudentsListPage.tsx` | S-US2.1–S-US2.5 (FE), S-US3.1, S-US3.2 (FE), S-X.1 (không dấu hiệu phía học viên) | UX-01, UX-02, UX-03, REL-04 (FE), SEC-04 | Claude (developer agent) | M (2) |
| U5 | Tích hợp & kiểm chứng | Tắt MSW, chạy với BE thật; Playwright luồng đầy đủ; đo lại NFR hiệu năng; kiểm tay SC-P03 | FE `frontend/e2e/self-signup-placement.spec.ts`; `perf/placement-attempt.js` (chạy lại); quickstart.md | US1–US3 (e2e) | PERF-02, SEC-01 (ma trận đủ), UX-01 (đo tay) | #1 + Claude | S (0,5–1) |

**Tổng**: BE ≈ 4,5 · FE ≈ 2,5 ngày-người. Đường găng: U1 → U2 → U3 → U5 ≈ 5–5,5 ngày → xong khoảng **2026-12-06**, còn dư cho deploy VPS và báo cáo.

---

## Dependency DAG

```mermaid
graph LR
  U1[U1 Nền BE + skeleton] --> U2[U2 Bộ sinh + tự sinh]
  U1 --> U4[U4 FE nháp]
  U2 --> U3[U3 API nháp]
  U3 --> U5[U5 Tích hợp & kiểm chứng]
  U4 --> U5
  U2 -. hợp đồng .- U4
  U3 -. hợp đồng .- U4
```

| Unit | Phụ thuộc cứng | Lý do |
|------|----------------|-------|
| U1 | — | Nền: migration, entity, snapshot, reader, guard, mã lỗi, event, client FE |
| U2 | U1 | Cần DRAFT + cột `source*`, `DiagnosisSnapshot`, `PlacementDiagnosisReader`, event `PathDraftReady` |
| U3 | U2 | Sinh lại gọi `PathDraftService` + `PathDraftGenerator`; IT duyệt/bỏ cần nháp do bộ sinh tạo |
| U4 | U1 | Dùng type + MSW handler của U1; hành vi theo contracts (không chờ BE) |
| U5 | U3, U4 | Nối API thật và e2e cần đủ BE + FE |

Không chu trình (mọi cạnh đi từ unit số nhỏ sang số lớn). Một dòng: `U1→U2→U3→U5; U1→U4→U5`.

---

## Thứ tự giao (bolts)

| Bolt | Units (chạy song song được) | Điều kiện vào | Điều kiện xong (Definition of Done) |
|------|------------------------------|---------------|-------------------------------------|
| B1 | U1 | nfr.md, unit-of-work.md được duyệt | `./mvnw -B verify` xanh (gồm `ModularityTests`, Flyway validate); `GET path-draft` 200 cho giáo vụ, 404 cho học viên (IT + dòng matrix); FE lint/test/build xanh |
| B2 | U2, U4 | B1 Done | U2: `PathDraftGeneratorTest` ≥ 8 ca xanh (viết trước), `PathDraftGenerationIT` (tự sinh, idempotent, lượt cũ, song song); U4: Vitest panel/editor/nhãn xanh trên MSW |
| B3 | U3 | U2 Done | IT duyệt/lưu trữ/bỏ/sinh lại/quyền 404/ẩn danh xanh; `AuthorizationMatrixIT` có đủ 7 endpoint |
| B4 | U5 | U3, U4 Done | Playwright `self-signup-placement` xanh tới bước học viên thấy lộ trình; `AttemptSubmitQueryCountIT` ≤ 10; k6 đạt NFR002 PERF-01; kiểm tay quickstart < 10 phút ghi vào audit |

U4 bắt đầu ở B2 song song U2 (người khác làm), có thể kéo sang B3 nếu cần; chỉ cần Done trước B4.

---

## Tệp dùng chung dễ xung đột

| Tệp / vùng | Unit | Quy ước |
|------------|------|---------|
| `db/migration/V202611301000__learning_path_draft.sql` | U1 | Chỉ U1; một migration duy nhất. Cần leader review (schema dùng chung, plan.md Governance) |
| `shared/web/ErrorCode.java`, `LearningEvents.java` | U1 | U1 thêm đủ 3 mã + 2 event; unit sau chỉ dùng |
| `LearningNotificationListener.java` | U2, U3 | Mỗi unit một handler, khác bolt |
| `AuthorizationMatrixIT.java` | U1, U3 | U1 thêm dòng GET; U3 thêm 6 dòng còn lại |
| `lib/api/learning.ts`, `mocks/handlers/learning.ts` | U1, U4 | U1 viết đủ type/hàm/handler theo contract; U4 chỉ sửa nếu lệch contract |
| `LearningPathEditor.tsx` | U4 | Chỉ U4; giữ nguyên hành vi 001 (bắt lý do), `LearningPathEditor.test.tsx` cũ phải xanh |

---

## Map story → unit

| Story | Unit |
|-------|------|
| S-US1.1–S-US1.6 | U2 |
| S-US2.1–S-US2.5 | U3 (BE) + U4 (FE) |
| S-US3.1, S-US3.2 | U3 (BE) + U4 (FE) |
| S-US3.3 | U2 |
| S-X.1 | U1 (guard), U3 (ma trận), U4 (không dấu hiệu phía học viên), U5 (e2e) |
| FR-P18 (gap, không có story) | U1 (cột, `deleteByStudent` sẵn có), U3 (IT ẩn danh) |

Kiểm phủ: US1 → U2; US2 → U3 + U4; US3 → U2 (S-US3.3) + U3 + U4. Mọi US1–US3 có ít nhất một unit.

## Tiêu chí hoàn thành mỗi unit

- Cổng chất lượng constitution: test trọng yếu viết trước (bộ sinh, quyền), IT trên PostgreSQL Testcontainers, CI xanh, `ModularityTests` xanh.
- Review độc lập đạt (`verify`); FE theo style đã duyệt (nền ngà, nhấn đất nung), không icon trang trí.
- Không push/PR khi người dùng chưa yêu cầu.

## Open questions

1. P-1..P-5 trong nfr.md §4 (va chạm sinh song song, IT đếm SQL, 404 vs 409 khi nháp bị thay, múi giờ, S-US1.6 lỗi thời).
2. U5 ghi owner chung; nếu người dùng muốn Claude chạy cả e2e/k6 thì đổi owner thành Claude.
