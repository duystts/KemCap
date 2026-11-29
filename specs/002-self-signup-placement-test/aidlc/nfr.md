# NFR Requirements & Design — Tự đăng ký, test thử trình độ và công cụ soạn bài kiểm tra (002)

**Nguồn**: spec.md (Success Criteria, FR-S01..S28, Edge Cases, Clarifications M-1..M-21), plan.md (Technical Context,
Constitution Check, Rủi ro), research.md (R-01..R-17), data-model.md, contracts/rest-api.md,
contracts/events-and-ports.md, quickstart.md, aidlc/stories.md, aidlc/reverse-engineering.md (viết tắt RE),
constitution v1.0.1 (viết tắt `const`). Kế thừa NFR của 001 (`specs/001-personalized-english-tutoring/aidlc/nfr.md`,
viết tắt `NFR001`) khi không nói khác.
**Stage**: AI-DLC 3.2 + 3.3 · **Ngày**: 2026-11-19 · **Trạng thái**: Draft, tự duyệt theo ủy quyền 2026-11-19, chờ người dùng review.

Quy ước:

- Trích dẫn dạng `file:dòng`, đường dẫn tương đối so với `specs/002-self-signup-placement-test/`.
  Code: `BE` = `backend/src/main/java/com/englishplatform`, `FE` = `frontend/src`.
- **Ưu tiên**: **Must** = bắt buộc trước khi merge feature 002 vào `main` · **Should** = nên có, cắt được nếu thiếu thời gian ·
  **Later** = ghi nhận, kiểm chứng sau.
- **(đề xuất)** = yêu cầu architect suy ra từ nguồn được trích, chưa có số trong spec/plan; cần duyệt (xem §4).
- **Bộ dữ liệu đo**: bài test 60 câu (40 trắc nghiệm một đáp án, 10 nhiều đáp án, 2 nhóm nghe, 2 nhóm đọc, 2 tự luận) +
  dữ liệu quy mô 001 (seed `perf/seed.sql`). Đo trên laptop demo, PostgreSQL 16 Docker, một instance backend
  (plan.md:42). Công cụ đo: k6 có sẵn ở `perf/` (`perf/booking-and-join.js`, `perf/docker-compose.perf.yml`), miễn phí.
- Mọi cơ chế dưới đây **không thêm hạ tầng chạy thường trực** và **không thêm phụ thuộc backend** (plan.md:27, const III).

---

## 1. NFR Requirements

### 1.1 Performance & Timeliness (PERF)

| ID | Loại | Yêu cầu đo được | Nguồn | Ưu tiên |
|----|------|-----------------|-------|---------|
| NFR-PERF-01 | Latency | `POST /attempts/{id}/submit` với bài 60 câu (đã trả lời đủ) gồm chấm trắc nghiệm + tính kỹ năng + CEFR: **p95 < 500 ms**, p99 < 1.000 ms, 20 người dùng ảo đồng thời, lỗi 5xx = 0% | SC-S04 (spec.md:232), plan.md:37-38 | Must |
| NFR-PERF-02 | Latency | `PUT /attempts/{id}/answers/{questionId}`: **p95 < 200 ms** với 50 người làm bài đồng thời, mỗi người lưu 1 lần/giây | plan.md:39, R-12 (research.md:125) | Must |
| NFR-PERF-03 | Latency (media) | Phát âm thanh tệp 20 MB trên mạng nội bộ: từ lúc bấm phát đến khi có tiếng **< 2 s**; `GET /test-media/{id}` có header `Range` trả **206** với `Content-Range`, không đọc cả tệp vào heap | plan.md:40, R-04 (research.md:48), FR-S13 (spec.md:178) | Must |
| NFR-PERF-04 | Latency | **(đề xuất)** `GET /attempts/{id}` (đề 60 câu cho người làm + câu đã lưu): **p95 < 500 ms**; `GET /tests/{id}/draft` 60 câu: p95 < 500 ms | NFR001 PERF-01 (mức chung p95 < 500 ms) | Should |
| NFR-PERF-05 | Timeliness | Yêu cầu tư vấn, ghi danh tự đăng ký, tài khoản chờ đồng ý người giám hộ: thông báo trong hệ thống tới **100%** giáo vụ **≤ 1 phút** sau commit; IT khẳng định **≤ 5 s** | SC-S08 (spec.md:236), R-11 (research.md:117) | Must |
| NFR-PERF-06 | Timeliness (email) | Email xác thực: bản ghi `notification_dispatch` ở `SENT` **≤ 30 s** sau `POST /auth/register` khi SMTP hoạt động; **≥ 95%** email đến hộp thư **< 2 phút** (đo tay 20 lượt với nhà cung cấp SMTP demo) | SC-S02 (spec.md:230) | Must (đo tay: Should) |
| NFR-PERF-07 | Timeliness (job) | Lượt làm quá `deadline_at + 30 s` được tự nộp **≤ 90 s** sau `deadline_at` (job mỗi 60 s); mở lại lượt đã quá hạn thì tự nộp **ngay trong request đó** | FR-S16 (spec.md:184), R-12 | Must |
| NFR-PERF-08 | Frontend | **(đề xuất)** `@dnd-kit` và trình soạn chỉ nằm trong chunk lazy của trang soạn; bundle JS khởi tạo (gzip) tăng **≤ 15 KB** so với `main` trước feature | R-15 (research.md:152), NFR001 PERF-07 | Should |

### 1.2 Security (SEC)

| ID | Loại | Yêu cầu đo được | Nguồn | Ưu tiên |
|----|------|-----------------|-------|---------|
| NFR-SEC-01 | AuthZ | **100%** endpoint mới/sửa trong `contracts/rest-api.md` có dòng trong `AuthorizationMatrixIT` cho mọi actor (A, T, S, học viên khác, giáo viên khác, **học viên tiềm năng**, **giáo viên được giao chấm**); **0** lỗi. Endpoint public `/auth/*` mới có IT riêng (matrix bỏ qua `/api/v1/auth/`) | FR-S27 (spec.md:204), const V, rest-api.md:4 | Must |
| NFR-SEC-02 | AuthZ (phạm vi dữ liệu) | Truy cập lượt làm, kết quả, yêu cầu tư vấn, ghi danh, lần giao, tệp âm thanh của người khác → **404 `NOT_FOUND`**; giáo viên không phụ trách và không được giao chấm → 404; **0** rò qua danh sách/bộ lọc (`/grading/attempts`, `/tests`, `/test-assignments`) | FR-S27, S-X.1 AC1-2, quickstart.md bước 16, NFR001 SEC-02 | Must |
| NFR-SEC-03 | Che đáp án | **0** phản hồi tới người làm chứa `correct`, `correctOptionIds`, `explanation`, `rubric` khi: lượt `IN_PROGRESS`; lượt `PLACEMENT` ở mọi trạng thái; lượt `ASSIGNMENT` khi lần giao không `revealAnswers` hoặc chưa `COMPLETED`. `revealAnswers=true` chỉ hợp lệ khi `purpose=TEACHING` (422 `REVEAL_NOT_ALLOWED`) | FR-S20 (spec.md:188), SC-S05 (spec.md:233), M-2, M-19, R-12, R-17 | Must |
| NFR-SEC-04 | Chống dò email | `POST /auth/register` và `/auth/resend-verification` với dữ liệu hợp lệ: **status + body giống hệt nhau** (202) cho email mới, email đang chờ xác thực, email đã hoạt động, email của tài khoản giáo vụ tạo; **(đề xuất)** chênh lệch trung vị thời gian phản hồi giữa các nhánh **< 50 ms** (20 lần đo mỗi nhánh). 403 `EMAIL_NOT_VERIFIED`/`GUARDIAN_CONSENT_PENDING` **chỉ** khi mật khẩu đúng | FR-S03 (spec.md:165), M-5, R-02 (research.md:21), RE §9.1 R3 | Must |
| NFR-SEC-05 | Rate limit | Đăng ký **5 lần/IP/giờ**; gửi lại xác thực **3 lần/email/giờ** và **≥ 60 s** giữa hai lần; quên mật khẩu cùng mức; vượt → **429 `RATE_LIMITED`** kèm `Retry-After` (giây); bộ đếm kiểm **trước** mọi truy vấn DB và mọi BCrypt. Ngưỡng đổi qua `app.ratelimit.*` | FR-S03, R-05 (research.md:60), quickstart.md §1 | Must |
| NFR-SEC-06 | Token một lần | Token `EMAIL_VERIFY`: 256 bit ngẫu nhiên, lưu **SHA-256** (0 token thô trong bảng `auth_token`; token thô còn trong `event_publication`/`notification_dispatch.body_html` — xem RK-11), TTL **24 h** (`app.auth.email-verify-ttl`); cấp token mới thì **100%** token cũ bị thu hồi; hai request dùng cùng token song song → đúng **1** thành công, còn lại **410 `TOKEN_INVALID`** | FR-S02 (spec.md:164), data-model.md (auth_token), RE §9.1 | Must |
| NFR-SEC-07 | Phiên | **0** access/refresh token cấp cho tài khoản không `ACTIVE`; `ConsentGateFilter` vẫn chỉ cho `ACTIVE`; 4 điểm kiểm `ACTIVE` (login, refresh, `recordLogin`, filter) **không** được nới | FR-S04 (spec.md:166), R-01, R-02 | Must |
| NFR-SEC-08 | Upload | Chỉ nhận mp3/m4a/wav/webm, kiểm **cả đuôi tệp lẫn magic bytes** → sai: 422 `FILE_TYPE_NOT_ALLOWED`; > **20 MB** → 413 `FILE_TOO_LARGE`; `storage_key` do server sinh (UUID), **0** phần đường dẫn lấy từ tên tệp người dùng (path traversal = 0) | FR-S13, R-04, rest-api.md:55 | Must |
| NFR-SEC-09 | Media access | `GET /test-media/{assetId}` chỉ trả cho: người soạn, giáo vụ, người có lượt làm hoặc lần giao thuộc phiên bản dùng asset; còn lại 404. Phản hồi có `X-Content-Type-Options: nosniff`, `Content-Type` lấy từ bản ghi, không từ request | rest-api.md:56, R-04, FR-S27 | Must |
| NFR-SEC-10 | Ngoại lệ chặn email | Cờ `essential=true` của `DispatchService.notify` chỉ dùng cho template `verify-email`: **đúng 1** lời gọi trong code (test kiểm tra); email khác tới người chưa có đồng ý người giám hộ vẫn bị chặn như hiện nay | R-02, FR-030 (001), RE §9.1 R2, `BE/notification/internal/DispatchService.java:61-75` | Must |
| NFR-SEC-11 | Bề mặt công khai | **0** đường `permitAll` mới ngoài `/api/v1/auth/**`; `SecurityConfig` và `ConsentGateFilter` không phải sửa danh sách miễn kiểm | RE §9.3, `BE/shared/security/SecurityConfig.java:64-75` | Must |
| NFR-SEC-12 | Rate limiter tự vệ | **(đề xuất)** Bộ nhớ của `RateLimiter` bị chặn trên: tối đa **100.000** khóa, khóa hết cửa sổ bị dọn; khi đầy thì xóa khóa cũ nhất (LRU, research R-18) để không chặn người dùng thật và không OOM. Tấn công bằng 1 triệu IP/email giả không làm heap vượt giới hạn 1 GB của container (NFR001 SCAL-03) | R-05, NFR001 SCAL-03 | Should |

### 1.3 Privacy & Audit (PRIV)

| ID | Loại | Yêu cầu đo được | Nguồn | Ưu tiên |
|----|------|-----------------|-------|---------|
| NFR-PRIV-01 | Đồng ý | **100%** tài khoản `SELF` có `policy_consent` với phiên bản hiện hành, ghi **trong cùng giao dịch** tạo tài khoản; `acceptedPolicyVersion` khác phiên bản hiện hành → 400 | FR-S01 (spec.md:163), FR-030 (001) | Must |
| NFR-PRIV-02 | Ẩn danh hóa | Sau `StudentAnonymized`: `text_answer`, `grader_comment`, `selected_option_ids`, `audio_issue_reported`, `consultation_request.{phone, preferred_time, note, handler_note}` = rỗng/false ở **100%** bản ghi của học viên; `points`, `score`, `test_attempt_skill` còn nguyên; lần giao mở bị hủy; token xác thực bị thu hồi; ghi mới cho tài khoản đã ẩn danh → từ chối | FR-S28 (spec.md:205), S-X.2, data-model.md (Ẩn danh hóa) | Must |
| NFR-PRIV-03 | Logging | Log ứng dụng **không chứa**: mật khẩu, token xác thực thô, link xác thực, nội dung tự luận, nhận xét chấm, số điện thoại tư vấn; email chỉ ở mức DEBUG | const V, NFR001 PRIV-02 | Must |
| NFR-PRIV-04 | Tối thiểu dữ liệu | Giáo viên được giao chấm (không phụ trách) chỉ nhận **họ tên + bài làm** của lượt đó; DTO không có email, SĐT, ngày sinh; không truy cập được hồ sơ hay lượt khác của người làm | M-11, R-16 (research.md:158), FR-S27 | Must |
| NFR-PRIV-05 | Audit | **100%** thao tác nhạy cảm mới lưu ai/khi nào: xử lý tư vấn (`handled_by`, `handled_at`), chấm (`graded_by`, `graded_at`), giao chấm (`grader_id`), cho làm lại sớm (`granted_by`, `granted_at`, `used_at`), phân công giáo viên lần đầu (`teacher_assignment_history`, `from = NULL`), giao/hủy bài (`assigned_by`, `cancelled_at`) | data-model.md, NFR001 PRIV-04 | Must |
| NFR-PRIV-06 | Lưu giữ | **0** lệnh xóa cứng tài khoản/bài làm trong code nghiệp vụ (ngoại lệ: bài kiểm tra **chưa từng xuất bản**); tài khoản chưa xác thực không bị tự dọn, xử lý qua yêu cầu xóa dữ liệu | const V, R-09 (research.md:103), M-17 | Must |

### 1.4 Reliability & Integrity (REL)

| ID | Loại | Yêu cầu đo được | Nguồn | Ưu tiên |
|----|------|-----------------|-------|---------|
| NFR-REL-01 | Chấm điểm | Chấm đúng **100%** so với bảng đối chiếu tay: một đáp án đúng = đủ điểm, sai/bỏ trống = 0; nhiều đáp án chỉ đủ điểm khi tập chọn = tập đúng; CEFR theo `round(đạt/tối đa×100, 2)` với cận dưới `{20,40,60,75,90}` (19,99% → A1, 20% → A2, 89,99% → C1, 90% → C2); kỹ năng không có câu → "Chưa đánh giá", còn tự luận chưa chấm → pending, `cefr` null; thang 0–10 làm tròn 0,1 `HALF_UP`; điểm `NUMERIC`, **0** phép tính bằng `double` | FR-S10 (spec.md:175), FR-S17 (spec.md:185), FR-S26, SC-S04, R-14 (research.md:144), M-20 | Must |
| NFR-REL-02 | Đồng hồ server | `deadline_at = started_at + duration` theo `Clock` server; lệch đồng hồ máy người làm ±10 phút **không** đổi thời gian còn lại hiển thị (sai số ≤ 2 s); lưu câu sau `deadline_at + 30 s` → 409 `ATTEMPT_CLOSED` | FR-S16, R-12, plan.md:42 | Must |
| NFR-REL-03 | Không mất câu trả lời | **0** câu trả lời đã nhập bị mất khi: tải lại trang; mất mạng **≤ 60 s** rồi có lại trong thời gian làm bài; mở 2 thẻ (câu lưu sau cùng thắng). Lưu là upsert idempotent theo `(attempt_id, question_id)` | SC-S06 (spec.md:234), FR-S16, Edge Case 2 thẻ (spec.md:152) | Must |
| NFR-REL-04 | Tự nộp | **100%** lượt `IN_PROGRESS` quá hạn được nộp (`auto_submitted = true`) bởi đúng 1 instance job (ShedLock); chạy lại job không đổi kết quả đã nộp; nộp tay và job song song → đúng 1 lần chấm | FR-S16, R-12, NFR001 REL-07 | Must |
| NFR-REL-05 | Một lượt mở | Mỗi học viên tối đa **1** lượt `PLACEMENT` đang mở (mọi phiên bản) và tối đa 1 lượt mỗi lần giao; N request "Bắt đầu" song song → cùng một `attemptId`, 0 lỗi 500 | FR-S16, FR-S15, data-model.md (`test_attempt` unique), Edge Case đổi bài công khai | Must |
| NFR-REL-06 | Phiên bản bất biến | **0** thay đổi nội dung (`test_group`, `test_question`, `test_option`, các cột của `test_version`) khi `published_at IS NOT NULL` → `TEST_NOT_EDITABLE`; mỗi lần xuất bản tạo đúng 1 phiên bản mới; lượt làm cũ hiển thị và chấm theo đúng phiên bản đã làm | FR-S14 (spec.md:179), M-7, R-13 (research.md:135) | Must |
| NFR-REL-07 | Bất biến tuyển sinh | Tối đa **1** ghi danh `SELF` đang `PENDING_PAYMENT` và **1** yêu cầu tư vấn đang mở mỗi học viên, kể cả khi 2 request song song (đúng 1 thành công, còn lại 409); **0** ghi danh `ACTIVE` không có giáo viên (CHECK DB + `ENROLLMENT_TEACHER_REQUIRED`); tự hủy chỉ khi `SELF` + `PENDING_PAYMENT` + chủ sở hữu; số buổi, công nợ giữ bất biến của NFR001 REL-02, REL-03 | FR-S21..S23 (spec.md:192-194), M-4, R-07, data-model.md (enrollment) | Must |
| NFR-REL-08 | Event & thông báo | 10 event mới đi qua Event Publication Registry (0 event mất khi restart, NFR001 REL-04); mỗi thông báo có `dedupe_key` riêng (gửi ≤ 1 lần); listener của `TeacherReassigned`/`EnrollmentCreated` chịu được `teacherId/fromTeacherId = null` (0 NPE); email "có người đăng ký bằng email của bạn" ≤ 1 lần/giờ/tài khoản | events-and-ports.md, R-17 (M-5), RE §9.5 | Must |
| NFR-REL-09 | Đếm lượt nghe & làm lại | Số lần nghe đếm ở server theo `(attempt, group)`, tải lại trang không đặt lại; N request phát song song khi còn 1 lượt → đúng 1 thành công; quyền làm lại sớm dùng **đúng 1** lượt (2 request song song → 1 lượt mới); thời hạn 30 ngày tính từ `submitted_at` gần nhất | M-10, M-13, FR-S15, R-17 | Must |
| NFR-REL-10 | Bền tệp | **(đề xuất)** Thư mục `app.storage.local-dir` được sao lưu cùng lần với DB; diễn tập khôi phục DB + tệp trên máy khác cho **0** asset `FILE_NOT_FOUND` | plan.md (Rủi ro, tệp mất khi đổi máy), quickstart.md §1 | Should |

### 1.5 Usability (UX)

| ID | Loại | Yêu cầu đo được | Nguồn | Ưu tiên |
|----|------|-----------------|-------|---------|
| NFR-UX-01 | Trình soạn | Giáo vụ dùng lần đầu, không hướng dẫn riêng, soạn bài 20 câu có ≥ 1 nhóm nghe **< 30 phút**; đo với **≥ 2 người thử**, đạt khi cả hai đạt. Hỗ trợ: thêm câu 1 thao tác theo loại, tự lưu (debounce 1,5 s, chỉ báo "Đã lưu"), danh sách lỗi xuất bản bấm được để nhảy tới chỗ sai, tổng điểm theo kỹ năng luôn hiện | SC-S03 (spec.md:231), FR-S11 (spec.md:176), R-15 | Must (đo người dùng: Should) |
| NFR-UX-02 | Đăng ký | Hoàn tất đăng ký + xác thực (không tính chờ email) **< 3 phút** với **3/3** người thử; form ≤ 5 trường bắt buộc + 1 ô đồng ý; lỗi hiện tại từng ô | SC-S01 (spec.md:229), FR-S01 | Must (đo người dùng: Should) |
| NFR-UX-03 | Tiếng Việt | **100%** trong 19 mã lỗi mới (rest-api.md, mục Mã lỗi mới) có thông điệp tiếng Việt ở FE; 100% email mới viết tiếng Việt | const (Giao diện tiếng Việt), NFR001 UX-01 | Must |
| NFR-UX-04 | Thiết bị | Trang đăng ký, xác thực, trang chào, làm bài, kết quả, ghi danh/tư vấn dùng được ở viewport **360 px** không cuộn ngang; trình soạn tối ưu desktop **≥ 1280 px** (mobile chỉ cần xem được) | plan.md (Target Platform: desktop và mobile), NFR001 UX-03 | Must |
| NFR-UX-05 | Bàn phím | **100%** thao tác sắp xếp câu và lựa chọn làm được bằng bàn phím (nút lên/xuống), không bắt buộc kéo thả | R-15 | Must |

### 1.6 Portability, Maintainability, Cost (PORT, MAINT, COST)

| ID | Loại | Yêu cầu đo được | Nguồn | Ưu tiên |
|----|------|-----------------|-------|---------|
| NFR-PORT-01 | Provider swap | `FileStorage` là port trong `shared`, adapter `local` và `fake`, chọn bằng `app.providers.storage`; **0** import `java.nio.file`/`java.io.File` trong `identity`, `catalog`, `learning`, `billing`, `notification` ngoài package adapter; cùng một bộ contract test chạy xanh với cả hai adapter | const II, FR-S13, R-04, events-and-ports.md (Port mới) | Must |
| NFR-PORT-02 | Thay bộ đếm | `RateLimiter` là interface; nghiệp vụ chỉ phụ thuộc interface; chuyển sang bộ đếm dùng chung (khi > 1 instance) chỉ cần thêm một implementation + cấu hình, **0** dòng đổi ở controller/service | plan.md:139 (Ngưỡng kích hoạt), R-05 | Must |
| NFR-MAINT-01 | Ranh giới | `ApplicationModules.verify()` xanh; **0** module mới; **0** phụ thuộc `identity → catalog` và `catalog → learning` (tránh vòng) | const I, R-03, events-and-ports.md (API liên module) | Must |
| NFR-MAINT-02 | Test trọng yếu | Test viết **trước** code cho: `TestScoring`/`CefrBands`, đồng hồ + tự nộp, che đáp án, phân quyền mọi endpoint mới, tự ghi danh, rate limit, token xác thực, ẩn danh hóa dữ liệu mới; IT dùng PostgreSQL Testcontainers, **0** H2 | const IV, plan.md (Constitution Check IV) | Must |
| NFR-MAINT-03 | Schema | **100%** thay đổi schema qua migration mới dạng `V2026111912xx__*.sql`; **0** migration đã merge bị sửa | const V, data-model.md (đầu file), RE §4 | Must |
| NFR-MAINT-04 | Phụ thuộc | **0** phụ thuộc backend mới; FE chỉ thêm `@dnd-kit/core`, `@dnd-kit/sortable` bản ổn định đang bảo trì, tương thích React 19 | plan.md:27, const (Phiên bản) | Must |
| NFR-COST-01 | Chi phí | **(sửa 2026-11-25, constitution 1.1.0)** Hosting (VPS + tên miền) ≤ ~300.000 đồng/tháng; mọi dịch vụ khác gói free (Brevo, R2, link phòng họp ngoài); **0** thành phần hạ tầng mới (broker, Redis, CAPTCHA trả phí, object storage trả phí) | const III, plan.md, spec.md (Assumptions) | Must |

**Tổng**: 48 NFR · PERF 8 · SEC 12 · PRIV 6 · REL 10 · UX 5 · PORT 2 · MAINT 4 · COST 1. Must 44, Should 4 (PERF-04, PERF-08, SEC-12, REL-10); PERF-06, UX-01, UX-02 là Must nhưng phần đo tay với người dùng ở mức Should.

---

## 2. NFR Design

### 2.1 Performance

| NFR | Cơ chế thiết kế | Module / Port | Cách kiểm chứng |
|-----|-----------------|---------------|-----------------|
| PERF-01 | Submit trong một giao dịch: nạp phiên bản bằng 1 truy vấn theo `version_id` (câu + lựa chọn, fetch join, không N+1), chấm bằng hàm thuần `TestScoring` trên dữ liệu trong bộ nhớ, ghi `test_answer.points` + `test_attempt_skill` bằng batch. Index `test_answer(attempt_id)`, `test_question(group_id, position)`, `test_option(question_id)` | `learning/internal/test/delivery/AttemptService`, `scoring/TestScoring` | k6 `perf/placement-attempt.js` (mới) với bài 60 câu, 20 VU; IT kiểm số câu SQL khi submit ≤ 10 (Hibernate statistics) |
| PERF-02 | Upsert một câu bằng `INSERT … ON CONFLICT (attempt_id, question_id) DO UPDATE`; kiểm chủ sở hữu + trạng thái + hạn bằng một truy vấn theo `attempt_id`; không nạp lại cả đề | `delivery/AttemptService`, `AttemptController` | k6 cùng script: 50 VU lưu 1 lần/giây trong 5 phút; p95 lấy từ báo cáo k6 |
| PERF-03 | Controller trả `ResponseEntity<Resource>` từ `FileStorage.open`; Spring MVC tự xử lý `Range` (206). FE dùng `<audio preload="metadata">`. Upload ghi thẳng ra đĩa qua multipart (không giữ tệp trong heap) | `learning/internal/test/web/TestMediaController`, port `shared/storage/FileStorage` | IT: request có `Range: bytes=0-1023` → 206 + `Content-Range`; đo tay DevTools trên LAN với tệp 20 MB (ghi kết quả vào build-test) |
| PERF-04 | DTO "đề cho người làm" dựng từ một lần nạp phiên bản; cache trong bộ nhớ theo `version_id` **không** dùng (YAGNI) trừ khi đo không đạt | `delivery/AttemptView` | k6 thêm bước `GET /attempts/{id}` |
| PERF-05 | Event `ConsultationRequested`, `SelfEnrollmentCreated`, `GuardianConsentPending` → `@ApplicationModuleListener` (async sau commit) → `DispatchService.notify` cho mọi `findAdmins()`; thông báo trong hệ thống ghi ngay, email thử gửi ngay | `catalog`, `identity` (phát), `notification/internal/*NotificationListener` | IT dùng Awaitility: ≤ 5 s có bản ghi `notification` cho mọi ADMIN (R-11) |
| PERF-06 | `EmailVerificationRequested` → listener gửi ngay, lỗi thì `RetryDispatchJob` (60 s) thử lại; cờ `essential` để người dưới 16 tuổi vẫn nhận | `identity` (phát), `notification/IdentityNotificationListener`, `DispatchService` | IT với `FakeEmailSender`: dispatch `SENT` ≤ 30 s; đo tay 20 lượt với SMTP demo, ghi tỷ lệ < 2 phút |
| PERF-07 | `AutoSubmitJob` `@Scheduled(fixedDelay = 60 s)` + ShedLock chọn lượt có `deadline_at + 30 s < now`; `GET /attempts/{id}` gặp lượt quá hạn thì gọi cùng hàm nộp | `learning/internal/test/jobs/AutoSubmitJob`, `AttemptService.submitIfExpired` | IT với `Clock` giả: tiến đồng hồ qua hạn, chạy job, khẳng định `auto_submitted = true`; IT mở lượt quá hạn |
| PERF-08 | Trang trình soạn lazy qua `page()` trong router; `@dnd-kit` chỉ import trong `features/tests/authoring` | `FE/app/router.tsx`, `FE/features/tests/authoring` | So kích thước `dist/assets/index-*.js` (gzip) trước/sau trong build CI |

### 2.2 Security

| NFR | Cơ chế thiết kế | Module / Port | Cách kiểm chứng |
|-----|-----------------|---------------|-----------------|
| SEC-01 | Mỗi endpoint mới khai `@PreAuthorize` theo vai trò; `AuthorizationMatrixIT` đã tự kiểm mọi mapping `/api/v1/**` trừ `/auth/` phải có dòng (`backend/src/test/java/com/englishplatform/security/AuthorizationMatrixIT.java:548-560`). Thêm actor `PROSPECT` (STUDENT `ACTIVE` chưa có ghi danh kích hoạt) và `GRADER` (giáo viên được giao chấm, không phụ trách) | `shared/security`, controller của từng module; test `security/AuthorizationMatrixIT` | `AuthorizationMatrixIT` xanh (fail nếu thiếu dòng); `SelfSignupSecurityIT` cho `/auth/register`, `/auth/verify-email`, `/auth/resend-verification` |
| SEC-02 | Service kiểm sở hữu rồi ném `NOT_FOUND` (mẫu `StudentAccessGuard` có sẵn); giáo viên: `EnrollmentApi.isAssigned` hoặc `attempt.grader_id = me`; truy vấn danh sách lọc theo người gọi trong SQL, không lọc sau khi nạp | `learning/internal/test/*Service`, `catalog/internal/consultation`, `catalog/internal/enrollment/SelfEnrollmentService` | Dòng `OTHER_STUDENT`/`OTHER_TEACHER`/`GRADER` trong matrix → 404; IT danh sách trả 0 phần tử của người khác |
| SEC-03 | Hai DTO tách biệt: `AttemptView` (người làm, không có trường đáp án ở kiểu dữ liệu) và `AuthoringView` (người soạn). Kết quả: `correctOptionIds`/`explanation` chỉ gắn khi `source = ASSIGNMENT ∧ revealAnswers ∧ COMPLETED`. Preview dùng `AttemptView`; chấm thử preview trả điểm, không trả đáp án | `delivery/AttemptView`, `delivery/ResultAssembler`, `assignment/TestAssignmentService` | IT `AnswerLeakIT`: duyệt mọi phản hồi tới S/PROSPECT (đề, lưu câu, nộp, kết quả, `/me/attempts`, preview) và khẳng định JSON không chứa khóa `correct`, `correctOptionIds`, `explanation`, `rubric`; unit test `REVEAL_NOT_ALLOWED` |
| SEC-04 | `RegistrationService.register` luôn: kiểm rate limit → validate → luôn chạy **một** BCrypt encode (cả nhánh email đã tồn tại, giống `dummyHash` ở `BE/identity/internal/AuthService.java:37,61-62`) → ghi/ghi đè → phát event; email gửi bất đồng bộ sau commit nên không ảnh hưởng thời gian phản hồi. Vi phạm unique `lower(email)` do request song song bị bắt và trả 202 như thường. Login: so mật khẩu trước, chỉ sau khi đúng mới xét trạng thái để trả 403 | `identity/internal/RegistrationService`, `AuthService.login` | IT so sánh status + body 4 nhánh; test thời gian (20 lần/nhánh, so trung vị, chạy ở profile IT, có dung sai); IT login sai mật khẩu với tài khoản chờ → lỗi chung |
| SEC-05 | `RateLimiter.tryAcquire(bucket, key, limit, window)` cửa sổ trượt trong bộ nhớ; gọi đầu controller/service của `register`, `resend-verification`, `forgot-password`; `GlobalExceptionHandler` map `RATE_LIMITED` → 429 + `Retry-After`. Khóa: IP từ `request.getRemoteAddr()`, email đã `trim().toLowerCase()` | `shared/ratelimit/RateLimiter`, `RateLimitProperties`; `identity/internal/web/AuthController` | Unit test cửa sổ trượt với `Clock` giả; IT quickstart bước 4 (lần 6 → 429), resend lần 2 trong 60 s → 429 |
| SEC-06 | `AuthToken.Type.EMAIL_VERIFY`, `TokenHasher` (SHA-256) có sẵn; cấp mới = `revokeAll(user, EMAIL_VERIFY)` rồi lưu; xác thực bằng `markUsedIfUnused` (cập nhật có điều kiện) | `identity/internal/EmailVerificationService`, `AuthTokenRepository` | IT: link cũ sau khi gửi lại → 410; hai luồng song song cùng token → 1 × 200, 1 × 410; IT token quá 24 h (Clock giả) → 410 |
| SEC-07 | `AuthService.login` trả `BusinessException(EMAIL_NOT_VERIFIED / GUARDIAN_CONSENT_PENDING)` **trước** khi phát token; không đổi `isActive()`, `recordLogin`, refresh, `ConsentGateFilter` | `identity/internal/AuthService` | `AuthFlowIT` mở rộng: 403 không có `Set-Cookie`/access token; `ConsentGateFilterTest` giữ nguyên |
| SEC-08 | `spring.servlet.multipart.max-file-size=20MB`, `max-request-size=21MB`; `MaxUploadSizeExceededException` → 413 `FILE_TOO_LARGE`; `AudioFileInspector` đọc ≤ 16 byte đầu (ID3/MPEG frame, `ftyp` M4A, `RIFF…WAVE`, EBML webm) + đuôi; key = `audio/{uuid}` | `shared/storage`, `learning/internal/test/authoring/AudioAssetService` | Unit test magic bytes (tệp mẫu đúng + đổi đuôi .exe→.mp3); IT 21 MB → 413; unit test adapter `local` từ chối key chứa `..` |
| SEC-09 | `TestMediaController` hỏi `MediaAccessPolicy`: chủ asset / ADMIN / tồn tại `test_attempt` hoặc `test_assignment` của người gọi trên phiên bản có nhóm dùng asset | `learning/internal/test/web/TestMediaController` | Dòng matrix cho `GET /test-media/{assetId}` với 6 actor; IT header `nosniff` |
| SEC-10 | Thêm tham số `boolean essential` (overload giữ chữ ký cũ = false) cho `DispatchService.notify`; chỉ bỏ qua điều kiện `isAwaitingGuardianConsent`, **không** bỏ điều kiện ẩn danh hóa và dedupe | `notification/internal/DispatchService` | `NotificationDispatchTest`: essential vẫn chặn email ẩn danh; test quét mã nguồn (đọc file `.java`) khẳng định chỉ `IdentityNotificationListener` truyền `true` |
| SEC-11 | Mọi endpoint public mới đặt dưới `/api/v1/auth/` (contract đã đúng) | `identity/internal/web/AuthController` | Review PR: diff `SecurityConfig.java`, `ConsentGateFilter.java` rỗng. **Ngoại lệ đã ghi nhận**: U2 sửa `SecurityConfig.java` +2 dòng (review U2 F2), cần leader review |
| SEC-12 | `ConcurrentHashMap<key, Deque<Instant>>` có trần kích thước; dọn khóa hết hạn bằng `@Scheduled` mỗi 5 phút (sửa theo code, review U1 F5); đầy → xóa khóa cũ nhất (R-18) | `shared/ratelimit/InMemoryRateLimiter` | Unit test: 200.000 khóa giả → kích thước map ≤ 100.000, không ném lỗi |

### 2.3 Privacy & Audit

| NFR | Cơ chế thiết kế | Module / Port | Cách kiểm chứng |
|-----|-----------------|---------------|-----------------|
| PRIV-01 | `RegistrationService` lưu `UserAccount(SELF, PENDING_EMAIL_VERIFICATION)` + `PolicyConsent` trong cùng `@Transactional`; ghi đè (M-5) giữ bản consent cũ và thêm bản mới nếu phiên bản đổi | `identity/internal/RegistrationService` | IT: sau register có đúng 1 `policy_consent`; version sai → 400 |
| PRIV-02 | Listener `StudentAnonymized` idempotent: `learning/internal/test/TestAnonymizationListener` (bài làm, lần giao), `catalog/internal/AnonymizationListener` mở rộng (tư vấn); token đã được `AnonymizationService` thu hồi mọi loại (RE §9.10). Service ghi mới gọi `userDirectory.requireNotAnonymized` | `learning`, `catalog`, `identity` | `AnonymizationIT` mở rộng (quickstart bước 17): kiểm từng cột; chạy listener 2 lần không lỗi |
| PRIV-03 | Không log body request ở endpoint auth/attempt/consultation; thông điệp log dùng id, không dùng email/nội dung | mọi module | Review PR + test `OutputCaptureExtension` cho luồng register/verify: log không chứa token thô và mật khẩu |
| PRIV-04 | `GradingView` riêng cho người chấm: `{attemptId, studentName, answers, wordCount, audioIssueReported}` | `learning/internal/test/grading` | IT: `GRADER` gọi `/students/{id}/profile` → 404; JSON `GradingView` không có `email` |
| PRIV-05 | Cột audit theo data-model; `assignTeacher` lần đầu ghi `teacher_assignment_history(from_teacher_id = NULL)` | `catalog`, `learning` | IT kiểm cột audit sau mỗi thao tác |
| PRIV-06 | `DELETE /tests/{id}` chỉ khi chưa từng xuất bản; không có job dọn tài khoản | `authoring/TestAuthoringService` | IT: xóa bài đã xuất bản → 409/422; review grep `deleteBy`/`DELETE FROM` trong code nghiệp vụ mới |

### 2.4 Reliability & Integrity

| NFR | Cơ chế thiết kế | Module / Port | Cách kiểm chứng |
|-----|-----------------|---------------|-----------------|
| REL-01 | `TestScoring` (hàm thuần, `BigDecimal`), `CefrBands` (5 cận dưới, kiểm tăng dần lúc xuất bản); dùng chung cho submit, chấm tay, preview score | `learning/internal/test/scoring` | Unit test viết trước: bảng ≥ 30 ca (biên 19,99/20/89,99/90, MULTI chọn thiếu/thừa, bỏ trống, kỹ năng 0 câu, pending, 0–10 HALF_UP ở x,x5); IT quickstart bước 9 |
| REL-02 | `GET /attempts/{id}` trả `deadlineAt` + `serverNow`; FE tính `offset = serverNow − Date.now()` lúc nạp và đếm ngược theo offset; BE từ chối lưu theo `Clock` server | `delivery/AttemptService`; FE `features/tests/taking/AttemptPage` | Unit test FE (Vitest, giả `Date.now` lệch ±10 phút); IT lưu lúc `deadline + 31 s` → 409 |
| REL-03 | FE: hàng đợi câu chưa lưu theo `questionId` (giá trị mới nhất thắng), debounce 1 s, thử lại có backoff (1, 2, 4… tối đa 10 s) tới khi thành công hoặc 409; sao lưu hàng đợi vào `localStorage` theo `attemptId`, xóa khi nộp; chỉ báo "Đang lưu / Đã lưu / Mất kết nối". BE upsert idempotent | FE `features/tests/taking/useAnswerQueue`; BE `AttemptService.saveAnswer` | Vitest + MSW (lỗi mạng 3 lần rồi thành công); Playwright: `context.setOffline(true)` 30 s, trả lời 3 câu, online lại, tải lại trang → 3 câu có trên server |
| REL-04 | Nộp dùng cập nhật có điều kiện `UPDATE test_attempt SET status=… WHERE id=? AND status='IN_PROGRESS'` (hoặc `@Version`); bên thua đọc lại kết quả. Job ShedLock `lockAtMostFor = PT5M` | `delivery/AttemptService.submit`, `jobs/AutoSubmitJob` | IT song song (2 luồng submit + job) → 1 lần chấm, `score` không đổi |
| REL-05 | Unique một phần trên `test_attempt` (đề xuất sửa: `(student_id) WHERE status='IN_PROGRESS' AND source='PLACEMENT'`, xem §4 P-2) và `(assignment_id)`; `start` bắt `DataIntegrityViolation` rồi trả lượt đang mở | `delivery/AttemptService.start`, migration learning | IT 5 request song song → cùng id; IT đổi bài công khai khi đang làm → vẫn trả lượt cũ |
| REL-06 | `TestVersion.requireDraft()` trong mọi thao tác ghi; `PUT /tests/{id}/draft` chỉ ghi vào `draft_version_id`; xuất bản = đặt `published_at`, `current_version_id`, xóa `draft_version_id`; sửa bài đã xuất bản = sao chép sâu sang bản nháp mới (dùng chung asset) | `authoring/TestAuthoringService`, `TestVersion` | Unit test domain; IT quickstart bước 7 và S-US2.11 (lượt cũ giữ đề cũ) |
| REL-07 | Unique một phần `enrollment(student_id) WHERE source='SELF' AND status='PENDING_PAYMENT'`, `consultation_request(student_id) WHERE status IN ('NEW','CONTACTED')`; CHECK `status IN ('PENDING_PAYMENT','CANCELLED') OR teacher_id IS NOT NULL`; `EnrollmentApi.activateOnFirstPayment` ném `ENROLLMENT_TEACHER_REQUIRED` khi `teacherId == null` (billing rollback cả payment) | `catalog/internal/enrollment`, `catalog/internal/consultation`, `billing/internal/PaymentService` | IT song song 2 request → 1 × 201, 1 × 409; `BillingFlowTest`/`EnrollmentApiIT` thêm ca chưa có giáo viên; quickstart bước 13-14 |
| REL-08 | Event record public ở package gốc; listener `@ApplicationModuleListener`; dedupe theo bảng ở events-and-ports.md (ví dụ `user:{id}:verify:{tokenId}`, `user:{id}:signup-existing:{yyyyMMddHH}`); rà mọi listener `TeacherReassigned`, `EnrollmentCreated` | `notification/internal/*`, `scheduling` listener | IT phát lại event 2 lần → 1 dispatch; IT `assignTeacher` lần đầu (`from = null`) → 0 lỗi listener, `event_publication` hoàn thành |
| REL-09 | `test_attempt_play` tăng bằng `INSERT … ON CONFLICT DO UPDATE SET plays = plays + 1 WHERE plays < max` và đọc số dòng ảnh hưởng; override dùng `UPDATE … SET used_at = now WHERE id=? AND used_at IS NULL` | `delivery/AttemptService.play`, `placement/PlacementService` | IT song song; IT quickstart bước 11 |
| REL-10 | Ghi rõ trong quickstart: sao lưu `data/files` cùng DB; khi lên nhiều máy thì chuyển adapter S3/R2 (GĐ2) | `deploy/` (tài liệu) | Diễn tập khôi phục thủ công, ghi kết quả |

### 2.5 Usability

| NFR | Cơ chế thiết kế | Module / Port | Cách kiểm chứng |
|-----|-----------------|---------------|-----------------|
| UX-01 | Thanh "Thêm câu" với 5 nút (một đáp án, nhiều đáp án, tự luận, nhóm nghe, nhóm đọc); sửa tại chỗ; nhân bản câu 1 thao tác; xóa có hoàn tác trong phiên (undo stack bộ nhớ); `PUT /draft` trả `issues` để hiện lỗi sớm; thanh tổng điểm theo kỹ năng | FE `features/tests/authoring` | Phiên thử với ≥ 2 người (giáo vụ hoặc người không thuộc team), bấm giờ, ghi vào build-test; Vitest cho reducer undo |
| UX-02 | Form: họ tên, email, ngày sinh, mật khẩu, (SĐT tùy chọn), ô đồng ý có link `/policy`; validate zod tại chỗ; sau gửi hiện trang "kiểm tra email" + nút gửi lại | FE `features/auth/RegisterPage` | Phiên thử 3 người bấm giờ; Playwright smoke |
| UX-03 | Bảng `errorMessages` của FE thêm 19 mã; template email tiếng Việt | FE `lib/api`, BE `templates/email` | Unit test FE: mọi mã trong danh sách contract có thông điệp |
| UX-04 | Layout một cột cho trang người làm bài; điều hướng câu dạng lưới số câu cuộn được | FE `features/tests/taking`, `features/prospect`, `features/auth` | Playwright viewport 360×740: `scrollWidth ≤ clientWidth` |
| UX-05 | Nút lên/xuống cạnh tay kéo; `@dnd-kit` `KeyboardSensor` | FE `features/tests/authoring` | Testing Library: sắp xếp bằng phím, không dùng chuột |

### 2.6 Portability, Maintainability, Cost

| NFR | Cơ chế thiết kế | Module / Port | Cách kiểm chứng |
|-----|-----------------|---------------|-----------------|
| PORT-01 | `FileStorage`, `StoredFile` ở `shared/storage`; `LocalDiskFileStorage` `@ConditionalOnProperty(app.providers.storage=local, matchIfMissing=true)`, `InMemoryFileStorage` (`fake`) cho profile test, theo mẫu `EmailSender` (RE §5) | `shared/storage` | `FileStorageContractTest` trừu tượng, hai lớp con chạy cho hai adapter; test quét import (đọc mã nguồn hoặc ArchUnit-lite bằng Modulith `JavaClasses` có sẵn) |
| PORT-02 | Interface `RateLimiter` + `InMemoryRateLimiter`; cấu hình `app.ratelimit.*` | `shared/ratelimit` | Review: controller chỉ inject interface |
| MAINT-01 | Theo quyết định ở events-and-ports.md: `prospect` tính ở catalog, kết quả test cho danh sách tư vấn do FE gọi `/students/{id}/proficiency` | mọi module | `ModularityTests` (`backend/src/test/java/com/englishplatform/ModularityTests.java:13-16`) |
| MAINT-02 | TDD cho danh sách trong NFR; Testcontainers `postgres:16` có sẵn | test | CI `./mvnw -B verify` |
| MAINT-03 | Dải số migration riêng cho mỗi unit (xem unit-of-work.md); Flyway `out-of-order: true` đã bật (RE §4) nên thứ tự merge không quan trọng | `db/migration` | Flyway validate trong IT; review |
| MAINT-04 | Chỉ sửa `frontend/package.json` cho `@dnd-kit` | FE | Diff `backend/pom.xml` rỗng |
| COST-01 | Đĩa local cho tệp, bộ nhớ cho rate limit, Mailpit/SMTP có sẵn | — | Review Constitution Check mỗi PR |

---

## 3. Rủi ro & đánh đổi

| # | Rủi ro | Giảm thiểu | Ảnh hưởng nguyên tắc |
|---|--------|------------|----------------------|
| RK-1 | Rate limit trong bộ nhớ mất khi restart và sai khi > 1 instance | Chấp nhận cho demo 1 instance (plan.md:139 đã có ngưỡng kích hoạt); `RateLimiter` là interface (PORT-02) | Không vi phạm; nếu lên > 1 instance phải ghi Complexity Tracking trước khi thêm bộ đếm dùng chung |
| RK-2 | Nhiều người đăng ký cùng mạng (wifi trung tâm, NAT trường học) chạm 5 lần/IP/giờ | Ngưỡng cấu hình được; giáo vụ vẫn tạo tài khoản thay; thông điệp 429 tiếng Việt gợi ý thử lại sau | — |
| RK-3 | IP sai sau reverse proxy (mọi người chung IP proxy) | `server.forward-headers-strategy=framework` khi có proxy (quickstart.md §1); demo laptop không có proxy | — |
| RK-4 | Kênh phụ thời gian ở `/auth/register` lộ email đã tồn tại | Luôn chạy 1 BCrypt, email gửi bất đồng bộ (SEC-04); test có dung sai nên chỉ phát hiện chênh lệch lớn | — |
| RK-5 | SC-S02 phụ thuộc nhà cung cấp SMTP miễn phí (chậm, vào spam) | Đo tay; thông điệp "kiểm tra thư rác" ở trang chờ; gửi lại link | Không thêm dịch vụ trả phí (const III) |
| RK-6 | Giới hạn lượt nghe chỉ chặn ở nút phát; ai biết URL vẫn tải tệp nhiều lần (R-17) | Chấp nhận cho test sơ bộ; ghi rõ trong tài liệu; nếu cần chặt hơn thì phát tệp theo token một lần (GĐ2) | — |
| RK-7 | Tệp âm thanh trên đĩa laptop mất khi đổi máy | REL-10, sao lưu cùng DB; adapter S3/R2 ở GĐ2 | — |
| RK-8 | Mốc 16 tuổi và việc gửi email xác thực trước khi có đồng ý người giám hộ chưa được pháp lý xác nhận (M-6) | SEC-10 giới hạn ngoại lệ đúng 1 template, dữ liệu tối thiểu | const V: chờ pháp lý |
| RK-9 | Người làm thấy kết quả chậm tới 90 s nếu đóng trình duyệt lúc hết giờ | Chấp nhận (PERF-07); mở lại lượt thì nộp ngay | — |
| RK-10 | Bộ nhớ rate limiter bị làm đầy bằng khóa giả | SEC-12 (trần kích thước + dọn) | — |

Không có mục nào cần Complexity Tracking ở thời điểm này.

---

## 4. Đề xuất sửa plan / tài liệu thiết kế (không tự sửa)

| # | Đề xuất | Lý do | File cần sửa |
|---|---------|-------|--------------|
| P-1 | Đếm rate limit đăng ký **cả theo email** (ví dụ 3 lần/email/giờ, dùng chung bucket với gửi lại link), thêm khóa `app.ratelimit.register-per-email-hour` | FR-S03 yêu cầu giới hạn "theo nguồn truy cập **và theo email**" cho cả đăng ký; R-05 chỉ đếm đăng ký theo IP, nên một người đổi IP vẫn dội email xác thực vào hộp thư nạn nhân (M-5 ghi đè + gửi link mới mỗi lần) | research.md R-05, quickstart.md §1 |
| P-2 | Đổi unique một phần thành `(student_id) WHERE status='IN_PROGRESS' AND source='PLACEMENT'` (bỏ `version_id`) | FR-S15/FR-S16: một lượt mở mỗi người; khi giáo vụ đổi bài công khai, unique theo phiên bản cho phép mở lượt thứ hai | data-model.md (`test_attempt`) |
| P-3 | Ghi rõ job tự nộp chọn `deadline_at + 30 s < now` | Nếu job nộp ngay tại `deadline_at` thì câu lưu trong 30 s ân hạn bị từ chối hoặc mất | research.md R-12 |
| P-4 | Đồng bộ tên event trong R-11 với contracts (`SelfSignupActivated` thay `GuardianConsentGrantedForSelfSignup`; `TestAttemptCompleted` thay `TestAttemptGraded`; thêm `SignupAttemptOnExistingAccount`) | Hai tài liệu đang lệch nhau | research.md R-11 |
| P-5 | Thêm dòng `POST /tests/{id}/preview/score` vào bảng contract | Endpoint chỉ được nhắc trong mô tả; `AuthorizationMatrixIT` sẽ fail nếu có mapping mà thiếu dòng | contracts/rest-api.md |
| P-6 | Bổ sung vào R-12: FE giữ hàng đợi câu chưa lưu, thử lại có backoff, sao lưu `localStorage` theo `attemptId` | SC-S06 nói "mất kết nối ngắn"; debounce 1 s một mình không chống được mất mạng | research.md R-12 |
| P-7 | Bổ sung vào R-05: trần kích thước + dọn khóa của `RateLimiter` | Endpoint công khai, bộ nhớ không chặn trên là điểm DoS | research.md R-05 |
| P-8 | Thêm vào Testing của plan: `perf/placement-attempt.js` (k6) và actor `PROSPECT`, `GRADER` trong `AuthorizationMatrixIT`; IT riêng cho endpoint `/auth/*` mới vì matrix bỏ qua tiền tố này (`AuthorizationMatrixIT.java:554`) | Để đo PERF-01/02/04 và SEC-01 | plan.md (Technical Context: Testing) |
| P-9 | Thay ví dụ tên migration "`V202611191200 … V202611191260__learning_tests`" bằng dải số theo unit (unit-of-work.md) | Tránh hai unit chạy song song chọn trùng số | plan.md (Source Code), data-model.md |
| P-10 | Ghi header `X-Content-Type-Options: nosniff` và `Content-Type` lấy từ bản ghi cho `GET /test-media/{assetId}` | Chặn trình duyệt đoán kiểu nội dung với tệp do người dùng tải lên | contracts/rest-api.md |

## 5. Câu hỏi mở

1. Nhà cung cấp SMTP nào dùng cho demo 002 (để đo SC-S02)? Mailpit chỉ đo được tới bước `SENT`.
2. Có áp rate limit cho `POST /auth/login` (NFR001 SEC-06 đã hoãn theo K3) không, khi 002 mở đăng ký công khai? Spec không yêu cầu; đề xuất để Should.
3. Có ai ngoài team thử công cụ soạn (UX-01) và đăng ký (UX-02) không? Nếu không, người thử là thành viên FE chưa xem trình soạn.
4. Pháp lý xác nhận M-6 (gửi email xác thực cho người dưới 16 tuổi) trước khi bật luồng thật.

---

## 5. Bổ sung 2026-11-25 (FR-S29–S32, FR-012 của 001, deploy thật)

Trạng thái §4 (P-1…P-10): **đã áp dụng hết** vào research, data-model, contracts, plan. §5 câu hỏi mở: (1) SMTP = **Brevo**; (2) rate limit login **đã chốt** ở R-05; (3) người thử UX = **thành viên nhóm, sau deploy**; (4) M-6 **giữ như hiện tại**, rủi ro pháp lý ghi RK-8.

| ID | Loại | Yêu cầu đo được | Nguồn | Ưu tiên |
|----|------|-----------------|-------|---------|
| NFR-REL-11 | Chẩn đoán | `Diagnosis` đúng **100%** so với bảng đối chiếu tay: mức đạt khi tỷ lệ ≥ 0,70 ở mức đó và mọi mức thấp hơn có câu; mức không có câu bỏ qua; `BELOW_A1`; kỹ năng có tự luận chưa chấm → `pending`; chủ đề yếu khi sai ≥ 0,50 với ≥ 2 câu; câu nhiều chủ đề tính cho mọi chủ đề; mức từ vựng theo tỷ lệ không đánh dấu ≥ 0,90; `BigDecimal`, 0 phép tính `double`. Ngưỡng đọc từ `app.placement.diagnosis.*` | FR-S17, FR-S31, SC-S09, R-20, R-21 | Must |
| NFR-REL-12 | Một giáo viên | **0** học viên có hai ghi danh chưa hủy với hai `teacher_id` khác nhau, kể cả khi 2 request tạo ghi danh/đổi giáo viên song song (đúng 1 thành công hoặc cả hai cùng giáo viên) | FR-S32, SC-S10, R-22 | Must |
| NFR-SEC-13 | IP thật sau proxy | Bản chạy sau Caddy bật `server.forward-headers-strategy=framework`; Caddy ghi đè `X-Forwarded-For` từ client không tin cậy; backend không mở cổng ra ngoài (chỉ `expose`). Kiểm: 6 lần đăng ký từ 2 IP khác nhau qua proxy → không bị 429 chung | R-05, R-24, RK-3 | Must |
| NFR-SEC-14 | Đánh dấu từ | Chỉ chủ lượt làm gọi được (người khác 404); phản hồi không chứa `correct`, `correctOptionIds`, `explanation`, `rubric` hay điểm từng câu khi lượt còn mở (thêm vào `AnswerLeakIT`); giới hạn 50 từ/câu, 64 ký tự/từ | FR-S30, SEC-03 | Must |
| NFR-SEC-15 | Link phòng họp | `meetingUrl` chỉ nhận `https://`; chỉ hai người của buổi nhận link và chỉ trong khung giờ mở phòng; FE mở bằng `noopener,noreferrer` | FR-012 (001), R-23 | Must |
| NFR-PRIV-07 | Ẩn danh hóa | Sau `StudentAnonymized`: **0** dòng `attempt_unknown_word` của học viên; `test_attempt_topic`, `test_attempt_knowledge`, `vocab_level` giữ nguyên | FR-S28 | Must |
| NFR-PERF-09 | Latency | `PUT /attempts/{id}/questions/{qid}/unknown-words`: p95 < 200 ms với 50 người làm đồng thời | R-21 | Should |
| NFR-SCAL-01 | Tải | Trên VPS 4 GB thật: **200 người dùng ảo đồng thời** (k6) duyệt trang, đăng nhập, xem lịch, làm test: API p95 < 500 ms, p99 < 1 s, 5xx = 0 | Góp ý giảng viên 2026-11-25, NFR001 PERF-01 | Must |

| # | Rủi ro mới | Giảm thiểu |
|---|---|---|
| RK-11 | Token thô còn trong `event_publication` và `notification_dispatch.body_html` (review U2 F3) | Bỏ `email`, `fullName` khỏi event (Should); dọn `event_publication` đã hoàn thành theo lịch; ghi đè `body_html` sau khi `SENT` với template có token (Should, P2) |
| RK-12 | Người làm đánh dấu từ thiếu → mức từ vựng cao hơn thực tế | Hiện song song tỷ lệ đúng câu `VOCAB`; ghi chú "kết quả sơ bộ" |
| RK-13 | Điều khoản CEFR-J chưa xác nhận từ nguồn chính thức | Kiểm cefr-j.org trước khi nạp dữ liệu vào bản thật; ghi nguồn trong trang chính sách/giới thiệu |
| RK-14 | Brevo free 300 email/ngày có thể vượt khi đông học viên | Theo dõi `notification_dispatch`; nâng gói khi cần (ghi Complexity Tracking) |
