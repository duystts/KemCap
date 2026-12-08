# Build & Test Report — U3 — 002-self-signup-placement-test

- **Ngày (UTC)**: 2026-11-19 (Maven kết thúc 18:45:09 UTC = 2026-11-20 01:45:09 +07:00)
- **Unit**: U3 (bolt B2, Ngân hàng đề — BE) — nhánh `feat/002-self-signup-placement-test`, HEAD `aa619a3` (merge U3 `df25f0a`, đã có U4 FE `46345bf`)
- **Tasks trong phạm vi**: T066–T088 — hoàn thành: 23/23 (đều đánh `[x]` trong tasks.md)

## 1. Build

| Thành phần | Lệnh | Kết quả | Ghi chú |
|------------|------|---------|---------|
| Backend (format + build + test) | `export JAVA_HOME="/c/Program Files/Java/jdk-21.0.12"; export PATH="$PATH:/c/Users/duyph/AppData/Local/Programs/DockerDesktop/resources/bin"; export TESTCONTAINERS_REUSE_ENABLE=false; cd backend && ./mvnw -B spotless:check verify` | PASS — `BUILD SUCCESS`, exit 0, 09:00 min | Spotless: "keeping 318 files clean - 0 needs changes to be clean" (55 đã sạch, 263 bỏ qua nhờ cache). Chạy song song với agent Maven khác ở worktree khác; tắt reuse Testcontainers. |
| Frontend build | `cd frontend && npm run build` | PASS — exit 0, built in 3.57s | Cảnh báo chunk > 500 kB (`ClassroomPage` 648.96 kB) có từ 001. Chunk `TestEditorPage` 79.31 kB (U4). |
| Frontend lint/prettier | — | NOT RUN | Không thuộc lệnh được giao cho lần verify này (U3 là BE); xem build-test-U4.md. |

## 2. Test

| Bộ test | Lệnh | Pass / Fail / Skip | Ghi chú |
|---------|------|--------------------|---------|
| BE unit test (surefire) | trong `./mvnw -B spotless:check verify` | 307 / 0 / 0 | Errors: 0. Gồm cả 4 lớp IT bị surefire bắt nhầm (xem Phát hiện #1): 23 test. |
| BE integration test (failsafe, Testcontainers PostgreSQL) | như trên | 216 / 0 / 0 | Errors: 0; Docker chạy được |
| FE vitest (toàn bộ) | `cd frontend && npm run test -- --run` | 185 / 0 / 0 (30 tệp) | exit 0, 97.04s |
| Backend chạy local (profile `local,demo-seed`) + T105 nối API thật | — | NOT RUN | Không chạy: một agent khác đang dùng Docker/Maven song song, và chạy local là tùy chọn. T105 (U4, Playwright smoke với BE thật) vẫn `[ ]` trong tasks.md → NOT RUN. |
| Quickstart §3 bước 7 qua API trên app chạy thật | — | NOT RUN (thủ công) | Nội dung bước 7 được phủ bằng `TestAuthoringIT` + `TestMediaIT` (Testcontainers), đều pass. |

Test mới/sửa của U3 (số test quan sát trong log):

| Test | Loại | Kết quả |
|------|------|---------|
| `learning.internal.test.scoring.TestScoringTest` (T066) | unit | 55 pass (SingleChoice 5, MultiChoice 36, Essay 5, Skills 4, Overall 5) — ≥ 30 ca |
| `learning.internal.test.scoring.CefrBandsTest` (T067) | unit | 7 pass |
| `learning.internal.test.authoring.TestValidatorTest` (T068) | unit | 26 pass |
| `learning.internal.test.authoring.AudioFileInspectorTest` (T069) | unit | 17 pass |
| `learning.internal.test.authoring.TestVersionTest` (T070) | unit | 8 pass |
| `learning.TestAuthoringIT` (T071) | IT | 12 pass (failsafe); cũng chạy ở surefire: 12 pass |
| `learning.TestMediaIT` (T072) | IT | 7 pass (failsafe); surefire: 7 pass |
| `learning.TestPreviewIT` (T073) | IT | 3 pass (failsafe); surefire: 3 pass |
| `learning.PlacementSettingIT` (T074) | IT | 3 pass |
| `security.AuthorizationMatrixIT` (T075, `rowsAuthoring002()`) | IT | 7 pass |
| `learning.internal.seed.TestDemoSeedIT` (T088) | IT | 1 pass (failsafe); surefire: 1 pass |
| `architecture.FileSystemImportTest` (sửa theo review U1 F3) | unit | 2 pass |
| `shared.storage.FileStorageContractTest` qua `LocalDiskFileStorageTest` | unit | 17 pass |
| `shared.storage.FileStorageContractTest` qua `InMemoryFileStorageTest` | unit | 8 pass |
| `ModularityTests` | unit | 2 pass |

Checkpoint U3 (tasks.md): `TestScoringTest`, `TestValidatorTest`, `TestAuthoringIT`, `TestMediaIT`, matrix — tất cả xanh.

## 3. Review độc lập (theo constitution)

| Nguyên tắc | Kết quả (Đạt / Vi phạm / N/A) | Bằng chứng (file:dòng) |
|------------|-------------------------------|------------------------|
| I. Modular Monolith | Đạt | Mã U3 nằm trong `learning/internal/test/**`; import ngoài module chỉ là public API `identity.Role`, `identity.UserDirectory`, `identity.UserView` và `shared.*`; `ModularityTests` 2 pass |
| II. Provider-Agnostic | Đạt | Âm thanh lưu qua port `shared.storage.FileStorage` (`learning/internal/test/authoring/AudioAssetService.java:24,58-61`), key `audio/{UUID}` không lấy từ tên tệp; contract test chạy trên cả adapter local và in-memory |
| III. Free-First & YAGNI | Đạt | Không thêm hạ tầng/thư viện; nhận diện tệp bằng magic bytes tự viết (`AudioFileInspector.java`) |
| IV. Kiểm thử trọng yếu | Đạt | Chấm điểm có unit test 55 ca; IT dùng Testcontainers PostgreSQL (216 IT pass); phân quyền soạn bài/âm thanh/placement trong `AuthorizationMatrixIT` pass |
| V. Bảo mật & Dữ liệu cá nhân | Đạt | Kiểm quyền ở BE: `TestController.java:44` `hasAnyRole('ADMIN','TEACHER')`, `PlacementSettingController.java:16` `hasRole('ADMIN')`, `TestMediaController.java:41,50`; `PaperView` không có trường đáp án (grep `correct|explanation|rubric` trong `delivery/PaperView.java` không khớp); schema qua migration mới `V202611191220__learning_test_authoring.sql`, không sửa migration cũ |

## 4. Phát hiện

| # | Mức độ | Mô tả | File | Đề xuất |
|---|--------|-------|------|---------|
| 1 | Thấp | Surefire (mẫu mặc định `**/Test*.java`) bắt cả `TestAuthoringIT`, `TestMediaIT`, `TestPreviewIT`, `TestDemoSeedIT` → 4 lớp IT chạy hai lần (pha test và integration-test), thêm ~45 s và làm số "unit" (307) gồm 23 test IT. Không gây fail. | `backend/pom.xml:158-169` (chỉ cấu hình failsafe, surefire mặc định) | Thêm `<excludes><exclude>**/*IT.java</exclude></excludes>` cho surefire, hoặc đổi tên lớp |
| 2 | Thông tin | T105 (nối FE U4 với API thật, Playwright smoke) chưa làm, BE không chạy local trong lần verify này | `specs/002-self-signup-placement-test/tasks.md:258` | Chạy BE `local,demo-seed` rồi làm T105 trước checkpoint B2 |
| 3 | Thông tin | Cảnh báo chunk > 500 kB khi build FE (có từ 001) | `ClassroomPage` bundle | Không thuộc U3 |

## 5. Verdict

**PASS_WITH_NOTES** — BE `spotless:check verify` xanh (307 surefire + 216 failsafe, 0 fail/skip), mọi test mới của U3 chạy và pass, FE test (185) và build vẫn xanh sau merge; ghi chú: IT chạy trùng ở surefire, BE local/T105 NOT RUN.

## Review

Reviewer độc lập (read-only), 2026-11-20, đọc mã U3 ở `aa619a3` (`learning/internal/test/**`, `learning/internal/seed/TestDemoSeed.java`, migration `V202611191220`, `AuthorizationMatrixIT.rowsAuthoring002`, `pom.xml`) đối chiếu constitution, tasks T066–T088, contracts/rest-api.md (learning — soạn bài), nfr.md, stories.md, spec M-7/M-8/M-15. Không chạy lại build; dựa trên kết quả build/test ở trên.

| Nguyên tắc | Kết quả | Bằng chứng |
|------------|---------|------------|
| I. Modular Monolith | Đạt (ghi chú F4) | Import ngoài module chỉ `identity.Role/UserDirectory/UserView` (public API) và `shared.*`; không FK sang module khác (migration dòng 2). Có vòng phụ thuộc giữa các package **trong** module learning (F4) — không vi phạm Modulith. |
| II. Provider-Agnostic | Đạt | `AudioAssetService.java:24,58-61` chỉ dùng port `FileStorage`; grep `java.nio.file`/`java.io.File` trong `learning/**` không khớp; `FileSystemImportTest` xanh. |
| III. YAGNI | Đạt | Không thêm hạ tầng/thư viện; nhận diện magic bytes tự viết (`AudioFileInspector.java`). |
| IV. Kiểm thử trọng yếu | Đạt | Chấm điểm 55 ca + CEFR 7, validator 26, phiên bản 8, upload 17; phân quyền 6+ actor ở `AuthorizationMatrixIT.java:243-265`; IT dùng Testcontainers. |
| V. Bảo mật | Đạt (ghi chú F1, F2) | `@PreAuthorize` lớp `TestController.java:44`, `PlacementSettingController.java:16`, `TestMediaController.java:41,50`; quyền theo bài ở `TestAuthoringService.java:287-313` (không thấy → 404); `PaperView.java:19-39` không có trường đáp án/giải thích/rubric ở kiểu dữ liệu; chấm thử trả điểm, không trả đáp án (`TestController.java:123-140`); migration mới, không sửa migration cũ. |

Đối chiếu task: T066–T088 đều có mã/test tương ứng (kể cả `MediaReadGrant` cho U5/U8, `demo/audio/listening-1.mp3`, seed 15+3+1+1 = 20 câu, 30 phút). Không phát hiện task `[x]` mà thiếu thật. T105 (U4) `[ ]` đúng hiện trạng.

Đánh giá các điểm làm khác task:

- `test_question.type VARCHAR(16)` (migration dòng 78-79): đúng — `SINGLE_CHOICE` dài 13 ký tự, VARCHAR(12) trong T076 là lỗi của tasks.md. Chấp nhận.
- `skill`/`points` nullable ở nháp (migration dòng 4-6, 81-83): hợp lý với FR-S11 (tự lưu bản dở) và FR-S12 ("câu thiếu kỹ năng hoặc điểm" là lỗi chặn xuất bản); `TestValidator.java:85-91` chặn khi publish, CHECK `points > 0` vẫn giữ. Chấp nhận.
- `rowsAuthoring002(...) throws Exception` (`AuthorizationMatrixIT.java:216`): `buildMatrix()` đã `throws Exception`; không ảnh hưởng. Chấp nhận.
- `TestDemoSeedIT` + mp3 demo: thêm test cho seed là điểm cộng; mp3 nằm trong `resources/demo/audio/` đi qua `AudioAssetService.store` → `FileStorage`. Chấp nhận (ghi chú nhỏ F6).
- Lưu nháp trả 400 khi tham chiếu audio không có quyền (`TestAuthoringService.java:364-369`): cần thiết về bảo mật — nếu không, giáo viên gắn UUID asset của người khác vào bài mình rồi được đọc qua `isUsedByTestOf` (`TestVersionRepository.java:26-33`), tức IDOR. Chấp nhận; nên ghi vào contract.
- Giáo viên nhân bản bài PLACEMENT giữ purpose PLACEMENT (`TestAuthoringService.java:253-258`): contract chỉ ràng buộc `POST /tests` ("T không chọn được PLACEMENT"), M-15 không nói về purpose khi nhân bản. Giữ PLACEMENT thực ra an toàn hơn cho SC-S05/M-2 (bản sao không giao được cho học viên vì giao chỉ nhận TEACHING/BOTH, nên không thể bật "cho xem đáp án" trên nội dung test đầu vào). Chấp nhận có điều kiện: phải chặn bài riêng (PRIVATE) được đặt làm test công khai (F1) và ghi quyết định vào decisions/contract.

Bảo mật bổ sung đã kiểm: key lưu `audio/{UUID}` do server sinh, tên gốc chỉ lưu metadata đã cắt path (`AudioAssetService.java:58,83-90`); kiểm đuôi + magic bytes ≤ 16 byte, Content-Type do server quyết (`AudioFileInspector.java:24-52`); > 20 MB → 413 (`AudioAssetService.java:42-44`); `GET /test-media` trả `nosniff`, `inline`, `private, no-store`, `Resource` cho Range 206 (`TestMediaController.java:49-60`), không quyền/không tồn tại → 404 như nhau (`AudioAssetService.java:74-81`); giáo viên chỉ thấy bài riêng của mình + thư viện đã xuất bản, lọc trong SQL (`TestRepository.java:24-37`); bản nhân bản của giáo viên lấy bản đã xuất bản, không lấy nháp chưa xuất bản của giáo vụ (`TestAuthoringService.java:244-247`); gỡ xuất bản bài đang công khai → 409 (`TestAuthoringService.java:226-235`); phiên bản đã xuất bản bất biến qua `requireDraft()` ở mọi điểm ghi (`TestVersion.java:72-98`, `TestGroup.java:75`, `TestQuestion.java:87`); khóa dòng khi ghi (`TestRepository.java:15-17`).

## Findings

| # | Mức | Mô tả | Bằng chứng | Đề xuất sửa |
|---|-----|-------|------------|-------------|
| F1 | NON-BLOCKING (major) | `PUT /placement/setting` nhận cả bài `PRIVATE` của giáo viên (chỉ kiểm `PUBLISHED` + purpose). Giáo viên tạo được bài `BOTH` riêng hoặc nhân bản bài PLACEMENT thành bài riêng; nếu giáo vụ chọn bài đó, giáo viên vẫn là người quản lý nội dung và mỗi lần xuất bản lại sẽ thay ngay đề test đầu vào công khai (M-7), trái tinh thần FR-S07 "chỉ giáo vụ đặt test đầu vào công khai". | `placement/PlacementSettingService.java:41-50`; `TestAuthoringService.java:142,253-258` | Thêm điều kiện `test.getScope() == TestScope.LIBRARY` (400 `VALIDATION_FAILED`) trong `set`, thêm 1 ca vào `PlacementSettingIT`; ghi quyết định "nhân bản bài PLACEMENT của GV giữ PLACEMENT" vào decisions/contract. |
| F2 | NON-BLOCKING (minor) | `GET /tests/{id}` cho giáo viên không phải chủ trả 200 với bài thư viện đã xuất bản (dùng `requireVisible`), trong khi contract ghi "A, T (chủ)". Chỉ là metadata, nhất quán với list/duplicate, nhưng lệch contract và matrix chưa phủ ca này. | `TestAuthoringService.java:94-97,291-294`; `contracts/rest-api.md:48` | Sửa contract thành "A, T (chủ hoặc bài thư viện đã xuất bản)" và thêm ca vào `TestAuthoringIT`; hoặc đổi sang `requireManageable`. |
| F3 | NON-BLOCKING (minor) | Surefire dùng mẫu mặc định `**/Test*.java` nên chạy lại `TestAuthoringIT`, `TestMediaIT`, `TestPreviewIT`, `TestDemoSeedIT` ở pha unit (+~45 s, số unit bị đếm lẫn 23 IT). Xác nhận phát hiện của quality. | `backend/pom.xml:158-169` (chỉ có failsafe, không cấu hình surefire) | Thêm `maven-surefire-plugin` với `<excludes><exclude>**/*IT.java</exclude></excludes>`. |
| F4 | NON-BLOCKING (minor) | Vòng phụ thuộc giữa package trong module learning: `authoring ↔ delivery` (`TestAuthoringService.java:6` / `PaperView.java:3-6`), `authoring ↔ placement` (`TestAuthoringService.java:7` / `PlacementSettingService.java:3-5`), `authoring ↔ scoring` (`TestValidator.java:3`, `TestAuthoringService.java:8-10` / `TestScoring.java:3-4`, `SkillResult.java:3`). Modulith không bắt (cùng module) nhưng U5/U8 sẽ dùng lại các package này. | như cột trái | Tách enum `QuestionType/Skill/GroupKind` sang package `test.model`; đưa `isPublicPlacement` sau một interface nhỏ trong `authoring` do `placement` triển khai (hoặc chuyển kiểm M-8 lên lớp web/service điều phối). Có thể thêm ArchUnit `slices().should().beFreeOfCycles()` cho `learning.internal.test.(*)`. |
| F5 | NON-BLOCKING (minor) | Dọn tệp khi lưu bản ghi lỗi không hiệu quả: `BaseEntity` là `Persistable` (isNew=true) nên `assets.save` chỉ `persist`, INSERT xảy ra lúc flush/commit, ngoài khối `try/catch`; lỗi DB (vd. CHECK/UNIQUE) sẽ để lại tệp mồ côi trong storage. | `AudioAssetService.java:65-70`; `shared/persistence/BaseEntity.java:17,43` | Dùng `assets.saveAndFlush(...)` trong `try`, hoặc đăng ký `TransactionSynchronization.afterCompletion(STATUS_ROLLED_BACK)` để `fileStorage.delete(key)`. |
| F6 | NON-BLOCKING (minor) | Seed demo: điều kiện bỏ qua chỉ là "đã có test công khai" → nếu giáo vụ bỏ cài đặt rồi khởi động lại với `demo-seed`, seed tạo bài + asset trùng. Bài Dạy học demo tắt xáo trộn nên đáp án đúng luôn ở vị trí đầu. | `TestDemoSeed.java:68-70,173,215-217` | Kiểm tồn tại theo tiêu đề/owner trước khi seed; bật `shuffleOptions=true` cho bài Dạy học hoặc đặt đáp án đúng ở vị trí khác nhau. |
| F7 | NON-BLOCKING (thông tin) | tasks.md T076 ghi `type VARCHAR(12)` và `skill/points NOT NULL`, khác migration (đúng). | `tasks.md:210`; migration dòng 78-83 | Cập nhật tasks.md/data-model.md cho khớp mã để U5/U8 không hiểu sai. |

**Verdict đề xuất: PASS_WITH_NOTES** — mọi nguyên tắc MUST của constitution được đáp ứng, task T066–T088 đủ và test trọng yếu (chấm điểm, validator, phiên bản, phân quyền) xanh; còn F1 (bài riêng của giáo viên có thể thành test đầu vào công khai) nên sửa trước khi U5 dùng `PlacementSettingService`, các mục còn lại là nhỏ.
