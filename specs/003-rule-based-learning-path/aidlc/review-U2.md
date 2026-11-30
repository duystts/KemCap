# Review độc lập — U2 (T017–T026 + sửa review-U1 F3–F6), feature 003

**Ngày**: 2026-12-01 · **Người review**: reviewer AI-DLC độc lập (chỉ đọc code, không chạy build/test)
**Phạm vi**: thay đổi chưa commit trên nhánh `feat/003-rule-based-learning-path`, phần backend —
`learning/internal/path/draft/{PathDraftGenerator, PathDraftProperties, PathDraftListener, PathDraftService}.java`,
`learning/internal/path/{DiagnosisSnapshot (chuyển từ path.draft), LearningPathRepository, LearningPathService}.java`,
`notification/internal/LearningNotificationListener.java`, `resources/templates/email/path-draft-ready.html`; test
`PathDraftGeneratorTest`, `PathDraftPropertiesTest`, `PathDraftGenerationIT`, `LearningNotificationListenerTest`,
`AttemptSubmitQueryCountIT`, `DiagnosisTest`, `PathDraftFoundationIT`. Không review `frontend/**`.
**Đối chiếu**: constitution 1.1.0, spec.md (FR-P01–P09, M-1, M-3, OQ-3, OQ-4, OQ-7, OQ-9), data-model.md (bảng luật
sinh), research.md R-03–R-08, aidlc/nfr.md (PERF-01..03, REL-01..03, TEST-01/02, CFG-01, SEC-04, PRIV-01, COST-01,
P-1, P-2, P-4), aidlc/stories.md (S-US1.x, S-US3.3), tasks.md T017–T026, review-U1.md.

Lưu ý: reviewer không có công cụ chạy lệnh (không có shell, không xem được `git diff`), nên đọc trực tiếp file và
**không xác nhận** được `./mvnw verify` / `ModularityTests` xanh. Cần bằng chứng chạy test trước khi đánh dấu verified.

## Review

### Constitution

| Nguyên tắc | Kết quả | Ghi chú |
|---|---|---|
| I. Ranh giới module | Đạt | `PathDraftService` chỉ dùng public API `catalog.EnrollmentApi`, `identity.UserDirectory`; notification chỉ nhận `learning.LearningEvents.PathDraftReady` (có `teacherId`, không gọi catalog — NFR-MAINT-01). `DiagnosisSnapshot` chuyển sang `learning.internal.path` gỡ được hai vòng package của review-U1 F5. |
| II. Provider-agnostic | Đạt | Bộ sinh không I/O, không AI; email đi qua `DispatchService` sẵn có. |
| III. YAGNI | Đạt | Không phụ thuộc/hạ tầng mới; không làm gì ngoài FR-P01–P09. |
| IV. Test trọng yếu viết trước | Đạt (có ghi chú) | `PathDraftGeneratorTest` 11 ca so khớp toàn bộ `PathSpec` (vượt ≥ 8 ca của SC-P02); IT thật trên Testcontainers. Nhánh thử lại của listener (P-1) chưa có test nào (F2). Không kiểm được thứ tự "viết trước" từ trạng thái hiện tại (chỉ dựa vào Javadoc và audit). |
| V. Phân quyền BE | Đạt | U2 không thêm endpoint; học viên GET path-draft → 404 được IT khẳng định lại. |
| V. Dữ liệu cá nhân | Đạt (có ghi chú) | Snapshot chỉ có số liệu tổng hợp + từ đánh dấu, không có đề/đáp án; log chỉ có id; bỏ qua học viên đã ẩn danh ở cả service lẫn listener thông báo. Có một khe chạy đua hiếm với ẩn danh hóa (F1). |

### Đối chiếu bảng luật sinh (data-model.md) với `PathDraftGenerator`

| Luật | Code | Kết quả |
|---|---|---|
| Mức hiện tại/mục tiêu; BELOW_A1 → A1; C2 → C2; tên "Lộ trình X → Y" | `PathDraftGenerator.java:66-67, 82, 186-188` | Đúng. `overallCefr` null hoặc lạ được coi là BELOW_A1 (`:66`). |
| Chặng 1: thứ tự trong kết quả, ≤ max, objective "Sai x/y …" | `:85-99` | Đúng (giữ thứ tự snapshot, `limit(maxWeakTopics)`). |
| Chặng 2: bỏ khi vocabLevel null; M kế tiếp trên A1<A2<B1<B2<ABOVE_B2 (M-3); mục mỗi mức A1..M có từ, chữ cái, ≤ max; không từ → "Mở rộng từ vựng mức M" | `:71-74, 101-124, 173-180, 190-192` | Đúng. B2 → "trên B2", ABOVE_B2 → "trên B2", BELOW_A1 → A1. Từ ở mức > M bị bỏ đúng luật. Sắp không phân biệt hoa/thường rồi nguyên dạng nên tất định. |
| Chặng 3: kỹ năng < Y theo mức tăng rồi enum; "Chưa đánh giá"; "Củng cố" ở cuối khi earned/max < ratio; C2 → "Duy trì và củng cố mức C2" | `:75-78, 130-159` | Đúng. OQ-3: GRAMMAR_VOCAB được tính là kỹ năng. |
| Ngưỡng 0.50 so bằng `compareTo` (review-U1 F6) | `:165-170` | Đúng: `earned.compareTo(ratio × max) < 0`, không chia, không phụ thuộc scale; max = 0 → không củng cố. Ca "1.0/2.000" đúng ngưỡng có test (`PathDraftGeneratorTest.java:315`). |
| Dự phòng: mọi chặng rỗng → "Lên mức Y" + "Mục tiêu học tập (giáo viên điền)" | `:79-81` | Đúng, kể cả snapshot gần như trống (`PathDraftGeneratorTest.java:272`). |
| PLANNED, targetDate null | `:201-204` | Đúng; IT kiểm lại trên DB (`PathDraftGenerationIT.java:81-88`). |

### Tiêu chí task

- T017 bảng ca: đủ 11 nhóm ca của task, so khớp toàn bộ cây; có vòng JSON (NFR-TEST-02) và đảo thứ tự đầu vào. Đạt.
- T018/T019 cấu hình: `@Validated` + ràng buộc đúng miền data-model (1–50, 1–200, (0, 1]); thiếu khóa → mặc định; test biên và ngoài miền làm context lỗi. Đạt (đóng review-U1 F7).
- T020 bộ sinh: đạt theo bảng trên.
- T021 service: `REQUIRES_NEW`; bỏ qua khi không phải lượt PLACEMENT COMPLETED, học viên đã ẩn danh, đã có lộ trình cùng `source_attempt_id`, nháp hiện tại từ lượt nộp muộn hơn (bằng thì vẫn thay — đúng OQ-9); xóa nháp cũ + `flush` trước khi chèn (unique index không deferrable); `saveAndFlush` để vi phạm index nổ ngay trong method; phát `PathDraftReady` trong transaction nên rollback thì không có event. Đạt (xem F3).
- T022 listener: lọc `source = "PLACEMENT"`, không nghe `TestAttemptResultUpdated` (M-1), thử lại đúng một lần. Đạt (xem F2, F5).
- T023 thông báo: GV (nếu có) + mọi giáo vụ, `aboutStudentId` = học viên, link theo vai trò, dedupe `path-draft:{pathId}:{userId}`, tiêu đề thêm "(đã thay bản cũ)", bỏ qua học viên đã ẩn danh, không gửi học viên. Link in-app tương đối/email tuyệt đối khớp quy ước sẵn có (`CatalogNotificationListener.java:51-68`). Đạt.
- T024 P-2: `@MockitoBean PathDraftListener` (`AttemptSubmitQueryCountIT.java:35`). Đạt.
- T025 IT: phủ (a)–(h). Đạt (xem F2 về P-1).
- T026 unit thông báo: có/không GV, `replaced`, học viên không nhận, học viên ẩn danh, template. Đạt.
- review-U1 F3: ca hòa tỷ lệ ở `DiagnosisTest.java:274-313` (cùng comparator `TOPIC_ORDER` mà reader dùng). Đạt.
- review-U1 F4: `LearningPathService.update` lọc DRAFT → 404 (`LearningPathService.java:76-80`), IT đổi sang `isNotFound()` (`PathDraftFoundationIT.java:163-169`). Đạt.
- review-U1 F5: `DiagnosisSnapshot` ở `learning.internal.path`; `LearningPath` không còn import `path.draft`. Đạt.
- review-U1 F6: xem bảng trên. Đạt.

### Các điểm kiểm theo yêu cầu

- **Idempotency khi event phát lại**: `existsBySourceAttemptId` trước mọi thay đổi (`PathDraftService.java:100`) + dedupe thông báo theo `pathId`; IT (c) khẳng định id/version không đổi, không thêm `PathDraftReady`, không thêm thông báo. Đạt (NFR-REL-01).
- **Lượt cũ không đè**: so `source_submitted_at` của nháp hiện tại (`:105, 139-143`); IT (d) dựng đúng tình huống tự luận chấm muộn. Đạt với nháp; còn hở với lộ trình đã duyệt (F3).
- **REQUIRES_NEW + thử lại 1 lần**: đúng thiết kế P-1; transaction trong bị rollback không làm hỏng transaction của listener. Chưa có test (F2); tốn 2 kết nối DB mỗi lần sinh (F5).
- **Transaction/flush khi thay nháp**: `delete` → `flush` → `saveAndFlush` (`:113-120`). Hai lần sinh cùng xóa một nháp: lần sau xóa 0 dòng → `@Version` ném `ObjectOptimisticLockingFailureException` → thử lại; hai lần cùng chèn khi chưa có nháp → `DataIntegrityViolationException` → thử lại → `existsBySourceAttemptId`/OQ-9 quyết định lại. Đúng.
- **Thông báo không gửi học viên, có `aboutStudentId`**: đúng (`LearningNotificationListener.java:258-309`; test `LearningNotificationListenerTest.java:414-418`; IT `PathDraftGenerationIT.java:107`).
- **Snapshot không chứa đáp án**: record chỉ có trường data-model; reader không dùng `ResultView`. Đạt (IT khóa cấm đã có ở U1).
- **IT không flaky**: chờ bằng Awaitility — `awaitDraft` ≤ 5 s và `awaitListenersDone` chờ hết `event_publication` có `studentId` (dựa `completion-mode: delete`, `application.yml:46`). Cách này chắc: `PathDraftReady` được ghi publication trong transaction trong (commit trước khi publication `TestAttemptCompleted` bị xóa), nên không có khe "đếm 0 nhưng còn việc". Listener lỗi → publication còn → test hỏng rõ ràng, không im lặng. Ngưỡng 5 s đúng NFR-PERF-01 nhưng có thể sát khi CI chậm (ghi chú, không thành finding).

### Đánh giá các điểm lệch developer tự báo

1. **Nhãn "Ngữ pháp và từ vựng"** — đã được chấp nhận; khớp T020/R-03 và FE. Không ý kiến.
2. **Bỏ qua khi có lộ trình mọi trạng thái cùng `source_attempt_id`** (R-05 chỉ nói nháp hoặc ACTIVE) — chấp nhận: ARCHIVED từ đúng lượt đó nghĩa là lượt đã được xử lý, sinh lại tự động là sai. Nhưng phương thức này dự kiến dùng lại cho "Sinh lại" ở U3 thì điều kiện này sẽ chặn sinh lại từ chính lượt đã sinh nháp/đã duyệt (F4).
3. **Thử lại cả `ObjectOptimisticLockingFailureException`** — chấp nhận, và cần thiết: va chạm "hai lần cùng xóa một nháp" hoặc GV đang lưu nháp (`OPTIMISTIC_FORCE_INCREMENT`) trong lúc sinh thay chỉ lộ ra dưới dạng lỗi khóa lạc quan, không phải vi phạm unique. Nên ghi vào R-05/P-1.
4. **`overallCefr` null coi như BELOW_A1** — chấp nhận: `Diagnosis.java:118-121` chỉ cho null khi chưa chấm câu nào, không xảy ra với lượt COMPLETED; chọn mặc định thấp nhất an toàn hơn ném lỗi làm kẹt publication.
5. **Email không có ngày** — chấp nhận: FR-P09 không yêu cầu ngày; không có ngày thì không có rủi ro múi giờ (P-4). Cần sửa văn bản T023 ("ngày theo Asia/Ho_Chi_Minh") cho khớp (F6).
6. **IT kiểm `PathDraftReady` qua bảng `notification`** — chấp nhận: `ApplicationEvents` gắn theo luồng test nên không thấy event phát từ listener async; kiểm qua thông báo là kiểm đầu-cuối mạnh hơn (người nhận, link, tiêu đề "đã thay"). Ca gọi thẳng service vẫn dùng `ApplicationEvents`.

## Findings

### F1 — minor — Khe chạy đua với ẩn danh hóa có thể để lại bản nháp (kèm từ đánh dấu) của học viên đã ẩn danh
- **Bằng chứng**: `backend/src/main/java/com/englishplatform/learning/internal/path/draft/PathDraftService.java:100` (kiểm
  `isAnonymized` một lần ở đầu transaction) và `:120` (chèn sau đó); `backend/src/main/java/com/englishplatform/learning/internal/ProfileAnonymizationListener.java:32`
  (`paths.deleteByStudent` chạy trong listener async riêng).
- **Mô tả**: trình tự (1) sinh nháp đọc `isAnonymized = false`; (2) ẩn danh hóa commit; (3) `ProfileAnonymizationListener`
  xóa lộ trình (chưa có nháp nào); (4) sinh nháp commit → còn một DRAFT có `diagnosis_snapshot` chứa từ đánh dấu của học
  viên đã ẩn danh, trái NFR-PRIV-01 ("0 dòng `learning_path` mọi trạng thái") và FR-P18. Thông báo thì an toàn (listener
  thông báo kiểm lại `anonymized`). Xác suất thấp (ẩn danh trong vài trăm ms sau khi chấm xong), nhưng hậu quả là dữ liệu
  cá nhân sót lại không ai thấy để xóa.
- **Đề xuất**: chọn một trong hai — (a) trong `generateFromAttempt` khóa dòng lượt `SELECT … FOR UPDATE` trên `test_attempt`
  (bảng của learning) trước khi kiểm `isAnonymized`, và cho `TestAnonymizationListener`/`ProfileAnonymizationListener`
  cập nhật/khóa cùng dòng đó trước khi `deleteByStudent`, để hai bên tuần tự; hoặc (b) đơn giản hơn: sau `saveAndFlush`
  kiểm `isAnonymized` thêm lần nữa ngay trước khi phát event, và trong `ProfileAnonymizationListener` xóa lộ trình **sau**
  khi đã chắc trạng thái ẩn danh đã commit (đã đúng) — kết hợp một job dọn/kiểm khi khởi động không cần thiết nếu chọn (a).
  Tối thiểu: ghi rủi ro vào nfr.md §3 nếu chấp nhận.

### F2 — minor — Nhánh thử lại của listener (P-1, NFR-REL-03 Must) không có test nào
- **Bằng chứng**: `backend/src/main/java/com/englishplatform/learning/internal/path/draft/PathDraftListener.java:35-42`;
  không có `PathDraftListenerTest` và `PathDraftGenerationIT` không có ca song song (grep `DataIntegrityViolation`/
  `ObjectOptimisticLocking` trong `backend/src/test` chỉ ra test của module khác); `aidlc/nfr.md:55` (REL-03: "IT 2 luồng
  song song … 1 DRAFT, 0 lỗi 500"). T040 (U3) chỉ phủ hai POST chen nhau, không phủ đường listener.
- **Mô tả**: đây là logic chống trùng (constitution IV xếp "chống trùng" vào trọng yếu); nếu ai đó đổi kiểu ngoại lệ bắt,
  hoặc bỏ `saveAndFlush` (để lỗi nổ lúc commit ngoài try), lỗi sẽ chỉ lộ ra khi chạy thật và publication kẹt tới lần khởi
  động lại (SC-P01).
- **Đề xuất**: thêm unit `PathDraftListenerTest` (mock `PathDraftService`): (1) lần đầu ném `DataIntegrityViolationException`
  → gọi lại đúng 1 lần; (2) tương tự với `ObjectOptimisticLockingFailureException`; (3) ném hai lần → ngoại lệ lan ra
  (publication giữ lại); (4) `source = "ASSIGNMENT"` → không gọi. Tốt hơn nữa: một ca IT gọi `generateFromAttempt` từ 2
  luồng với cùng/khác lượt (mẫu `AttemptConcurrencyIT`) → đúng 1 DRAFT, không ngoại lệ lọt ra.

### F3 — minor — Lượt nộp sớm hơn hoàn tất muộn vẫn sinh nháp khi lộ trình từ lượt mới hơn đã được duyệt hoặc nháp đã bị bỏ
- **Bằng chứng**: `backend/src/main/java/com/englishplatform/learning/internal/path/draft/PathDraftService.java:103-111`
  (chỉ so với DRAFT hiện tại); spec.md:38 (OQ-9).
- **Mô tả**: lượt A (có tự luận) nộp trước, lượt B nộp sau và sinh nháp; GV duyệt nháp B thành ACTIVE. Sau đó A được chấm
  xong → không còn DRAFT để so nên hệ thống sinh nháp từ A (dữ liệu cũ hơn lộ trình đang dùng) và báo GV + giáo vụ. Văn bản
  OQ-9/NFR-REL-02 chỉ nói "nháp hiện tại" nên code không sai chữ, nhưng sai tinh thần "chỉ lượt nộp muộn hơn hoặc bằng mới
  thay" và tạo thông báo gây nhầm.
- **Đề xuất**: bỏ qua khi tồn tại lộ trình `source = PLACEMENT` (DRAFT hoặc ACTIVE) của học viên có `source_submitted_at`
  muộn hơn `snapshot.submittedAt()` — ví dụ thêm `existsByStudentIdAndSourceSubmittedAtAfter(studentId, submittedAt)` (hoặc
  giới hạn trạng thái DRAFT/ACTIVE). Thêm một ca vào IT (d): duyệt nháp B (SQL `status = 'ACTIVE'`) rồi chấm A → không có
  DRAFT. Nếu muốn giữ hành vi hiện tại, ghi quyết định vào spec Clarifications OQ-9.

### F4 — minor — `generateFromAttempt` chưa dùng lại được cho "Sinh lại" (U3) như chữ ký gợi ý
- **Bằng chứng**: `PathDraftService.java:89-93` (tham số `actorId` "null = hệ thống tự sinh" ngụ ý người bấm dùng lại) và
  `:100` (`existsBySourceAttemptId` bỏ qua mọi trạng thái); spec.md FR-P16, US3 kịch bản 4; tasks.md:104 (T041 `regenerate`
  dùng `latestCompletedPlacement`).
- **Mô tả**: nếu U3 gọi lại phương thức này cho nút Sinh lại thì: có nháp từ chính lượt gần nhất (trường hợp phổ biến nhất,
  GV muốn bỏ chỉnh sửa) → trả rỗng; đã duyệt từ lượt gần nhất → không sinh được nháp mới. Không phải lỗi của U2 nhưng dễ dẫn
  tới cài đặt sai ở U3.
- **Đề xuất**: tách phần "quyết định" (bỏ qua theo REL-01/REL-02) khỏi phần "thay + lưu + phát event" (vd
  `replaceDraft(studentId, snapshot, actorId)` dùng chung); listener áp đủ luật bỏ qua, `regenerate` chỉ áp luật
  `replace=false → 409`. Ghi chú vào T041.

### F5 — minor — Mỗi lần sinh giữ 2 kết nối DB (listener REQUIRES_NEW lồng service REQUIRES_NEW)
- **Bằng chứng**: `PathDraftListener.java:30` (`@ApplicationModuleListener` = async + `@Transactional(REQUIRES_NEW)`) gọi
  `PathDraftService.java:92` (`REQUIRES_NEW`); `application.yml` không đặt kích thước pool Hikari (mặc định 10) và executor
  async mặc định 8 luồng.
- **Mô tả**: transaction ngoài của listener giữ một kết nối không dùng trong suốt lúc transaction trong chạy. Khi nhiều lượt
  test đầu vào chấm xong cùng lúc (k6 `perf/placement-attempt.js` 200 VU, NFR-SCAL-01), 8 luồng listener có thể chiếm tới 16
  kết nối trên pool 10, làm request HTTP nộp bài chờ kết nối (NFR-PERF-02) — chưa tới mức khóa chết vì 8 < 10, nhưng sát.
- **Đề xuất**: chạy lại `perf/placement-attempt.js` sau U2 như NFR-PERF-02 yêu cầu và ghi số vào build-test; nếu thấy chờ
  kết nối thì đổi listener sang `@Async @TransactionalEventListener` không `@Transactional` (Modulith vẫn theo dõi
  publication) để mỗi lần gọi service chỉ dùng 1 kết nối, hoặc nâng `spring.datasource.hikari.maximum-pool-size`.

### F6 — info — Văn bản task/nghiên cứu chưa khớp các quyết định lệch đã chấp nhận
- **Bằng chứng**: `tasks.md:56` (T021: "nháp hiện tại cùng `source_attempt_id` … hoặc ACTIVE đã duyệt từ đúng lượt"),
  `tasks.md:57` (T022: chỉ "vi phạm `learning_path_one_draft_uq`"), `tasks.md:58` (T023: "ngày theo `Asia/Ho_Chi_Minh` (P-4)"),
  `tasks.md:60` (T025 (a): "`PathDraftReady` phát" qua `@RecordApplicationEvents`), `research.md:37, 40`.
- **Đề xuất**: cập nhật T021/R-05 ("mọi trạng thái cùng `source_attempt_id`"), T022/R-05 (thử lại cả lỗi khóa lạc quan),
  T023 (email không có ngày; P-4 chỉ áp cho lý do duyệt/email duyệt ở U3), T025 (kiểm qua bảng `notification`); ghi các
  quyết định vào audit.md.

### F7 — info — Chưa có ca IT "học viên chưa có giáo viên" (S-US1.1 #5, S-US1.6 #2)
- **Bằng chứng**: mọi ca `PathDraftGenerationIT` dùng `pair()` có giáo viên; nhánh `teacherId = null` chỉ có ở unit
  `LearningNotificationListenerTest.java:421-439` và `PathDraftService.java:126`.
- **Đề xuất**: thêm một ca IT ngắn: học viên tiềm năng không có GV nộp lượt trắc nghiệm → có DRAFT, chỉ giáo vụ có thông báo
  `PATH_DRAFT_READY`. Không chặn.

### F8 — info — Ghi chú hiệu năng nhỏ
- **Bằng chứng**: `LearningPathRepository.java:24` (`existsBySourceAttemptId`) không có index trên `source_attempt_id`
  (migration `V202611301000__learning_path_draft.sql` chỉ có `learning_path_one_draft_uq`); `PathDraftService.java:114`
  (`paths.delete` qua cascade JPA nạp từng chặng rồi từng mục trước khi xóa).
- **Mô tả**: với 100–200 học viên không đáng kể; ghi lại để biết nếu bảng lớn lên. Không cần sửa trong 003 (không được sửa
  migration đã có; có thể thêm index ở migration sau nếu cần).

## Verdict đề xuất

**PASS_WITH_NOTES** — bộ sinh khớp 100% bảng luật data-model (kể cả BELOW_A1, C2, trên B2, rỗng, giới hạn, ngưỡng
`compareTo`), idempotency/OQ-9/REQUIRES_NEW-thử lại/thông báo đúng thiết kế và mọi MUST của constitution đạt; còn lại là
các điểm minor (khe đua hiếm với ẩn danh hóa F1, thiếu test nhánh thử lại F2, OQ-9 với lộ trình đã duyệt F3, chuẩn bị cho
U3 F4, kết nối DB F5) nên xử lý hoặc ghi quyết định trước khi đóng feature, với điều kiện `./mvnw verify` chạy xanh.
