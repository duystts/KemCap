# Research — 002 Tự đăng ký, test thử trình độ, công cụ soạn bài kiểm tra

**Ngày**: 2026-11-19 · Đầu vào: [spec.md](./spec.md), [aidlc/reverse-engineering.md](./aidlc/reverse-engineering.md) (viết tắt RE).
Mỗi mục trả lời một câu hỏi mở trong RE §10. Tất cả được tự duyệt theo ủy quyền 2026-11-19; người dùng review sau.

---

## R-01 Mô hình trạng thái tài khoản (RE §10.1, §9.1 R1)

- **Decision**:
  - Thêm một giá trị `UserStatus.PENDING_EMAIL_VERIFICATION`.
  - "Học viên tiềm năng" **không** là trạng thái lưu. Đó là `STUDENT` + `ACTIVE` + chưa có ghi danh nào từng được kích hoạt (spec M-1), tức không ghi danh nào có `activated_at`. Thông tin này do catalog tính và trả qua `GET /me/student-status` (identity không gọi catalog được vì catalog đã phụ thuộc identity).
  - Thêm cột `user_account.signup_source` (`ADMIN` | `SELF`).
  - Người dưới 16 tuổi đã xác thực email chuyển sang `AWAITING_GUARDIAN_CONSENT` (giá trị có sẵn).
- **Rationale**:
  - Ràng buộc "chỉ `ACTIVE` mới đăng nhập" ở 4 chỗ (login, refresh, `recordLogin`, `ConsentGateFilter`) được giữ nguyên. Đây là phần an toàn nhất.
  - Phần lớn giới hạn của FR-S05 đã có sẵn trong logic hiện tại: đặt lịch cần ghi danh `ACTIVE` (`BookingService.java:82-84`), mọi dữ liệu học viên đều lọc theo chủ sở hữu, nên học viên tiềm năng chỉ thấy danh sách rỗng.
  - Không phải đồng bộ trạng thái giữa identity và catalog khi có ghi danh đầu tiên.
- **Alternatives**: thêm `UserStatus.PROSPECT`. Bị loại vì phải sửa cả 4 điểm kiểm tra `ACTIVE` và mọi chỗ `requireActive`, đồng thời identity phải nghe `EnrollmentCreated`. Rủi ro lớn hơn mà không có lợi ích nào thêm.

## R-02 Đăng nhập ở trạng thái chờ (FR-S04) và email xác thực cho người dưới 16 tuổi (RE §10.2, R2)

- **Decision**:
  - `POST /auth/login` với mật khẩu **đúng** nhưng tài khoản không `ACTIVE` trả 403 kèm mã:
    - `EMAIL_NOT_VERIFIED`: FE hiện nút gửi lại link;
    - `GUARDIAN_CONSENT_PENDING`: FE hiện trang hướng dẫn chờ phụ huynh.
  - Mật khẩu sai thì vẫn trả lỗi chung như hiện nay. Không cấp token phiên cho tài khoản chờ. Cách này đáp ứng "đăng nhập chỉ thấy thông báo hướng dẫn" mà không mở phiên làm việc.
  - Email xác thực được miễn chặn trong `DispatchService` qua cờ `essential = true` trên lời gọi `notify`. Email xác thực là email giao dịch do chính người dùng yêu cầu, chứa dữ liệu tối thiểu.
  - Email báo "đã có đồng ý của người giám hộ" gửi sau khi đã có đồng ý, nên không vướng.
- **Rationale**:
  - Mã lỗi riêng chỉ trả **sau khi mật khẩu đúng**, nên không lộ email có tồn tại hay không (FR-S03).
  - Không có phiên thì không cần thêm lớp chặn theo trạng thái ở mọi endpoint.
- **Alternatives**:
  - (a) Cấp phiên giới hạn cho tài khoản chờ: phải thêm whitelist endpoint trong filter, rủi ro rò quyền.
  - (b) Bắt chờ đồng ý xong mới gửi email xác thực: mất bước xác minh email, giáo vụ không biết email có thật không.
- **Ghi chú pháp lý**: mốc 16 tuổi và nội dung chính sách vẫn chờ pháp lý trung tâm, như 001 (`application.yml` `guardian-consent-under-age`).

## R-03 Module sở hữu (RE §10.3)

- **Decision**: **không thêm module**. Lý do: constitution I liệt kê đúng 6 module, thêm module thì phải sửa constitution.
  - `learning`: bài kiểm tra, phiên bản, câu hỏi, lượt làm, chấm điểm, lần giao, cài đặt test đầu vào, kết quả theo kỹ năng. Package: `learning/internal/test/…`.
  - `catalog`: yêu cầu tư vấn (`catalog/internal/consultation`), tự ghi danh, cờ mở bán gói.
  - `identity`: tự đăng ký, xác thực email, nguồn tạo, nhánh đồng ý người giám hộ cho tài khoản tự đăng ký.
  - `shared`: port `FileStorage` (theo thiết kế của 001, plan §Structure) và tiện ích giới hạn tần suất.
- **Rationale**: bài kiểm tra là nghiệp vụ học tập, cùng nhóm với đánh giá năng lực và bài tập. Tư vấn và ghi danh là nghiệp vụ tuyển sinh và sở hữu gói, vốn đã ở catalog.
- **Alternatives**: module `assessment` mới. Hợp lý về sau, nhưng phải qua PR sửa constitution (leader + 1 thành viên). Ghi lại để cân nhắc khi `learning` quá lớn.

## R-04 Lưu trữ tệp âm thanh (RE §10.4)

- **Decision**:
  - Port `FileStorage` trong `shared`: `put(key, InputStream, size, contentType)`, `open(key)`, `delete(key)`.
  - Adapter `local`: thư mục đĩa, cấu hình `app.storage.local-dir`, mặc định `./data/files`. Chi phí 0 đồng, khớp với việc demo chạy trên laptop (R1-b của 001).
  - Adapter `fake`: lưu trong bộ nhớ, dùng cho test.
  - Chọn adapter bằng `app.providers.storage`.
  - Phát âm thanh qua endpoint backend có kiểm quyền `GET /api/v1/test-media/{assetId}`. Spring tự hỗ trợ Range khi trả `Resource`, nên tua được.
  - Kiểm định dạng bằng magic bytes cùng đuôi tệp; giới hạn 20 MB qua `spring.servlet.multipart`.
- **Rationale**: âm thanh của bài test đầu vào phải riêng tư (chỉ người có lượt làm hoặc người soạn mới tải được). Cách đơn giản nhất đáp ứng điều này là đi qua backend. Tệp ≤ 20 MB, ít người dùng đồng thời.
- **Alternatives**: S3/R2 với presigned URL (NFR-SEC-09 của 001). Thêm SDK và cấu hình bucket; để GĐ2, chỉ cần thêm adapter `s3` mà không đổi nghiệp vụ (FR-029).

## R-05 Giới hạn tần suất (RE §10.5)

- **Decision**:
  - `RateLimiter` dùng cửa sổ trượt trong bộ nhớ, đặt trong `shared` (không phụ thuộc thư viện ngoài).
  - Khóa đếm theo IP và theo email đã chuẩn hóa. Mặc định:
    - đăng ký: 5 lần mỗi IP mỗi giờ **và** 3 lần mỗi email mỗi giờ (chống dội email xác thực vào hộp thư người khác, FR-S03; nfr P-1);
    - đăng nhập: 10 lần sai mỗi email mỗi 15 phút và 30 lần mỗi IP mỗi 15 phút (NFR-SEC-06 của 001 làm luôn);
    - gửi lại email xác thực: 10 lần mỗi IP mỗi giờ (`resend-ip`, kiểm trước khi tra DB), 3 lần mỗi email mỗi giờ và tối thiểu 60 giây giữa hai lần. Bộ đếm theo email (`verify-mail-email`) **dùng chung** với đăng ký, nên một email nhận tối đa 3 thư xác thực mỗi giờ dù gửi từ đăng ký hay gửi lại (T245, T250);
    - quên mật khẩu: cùng mức.
  - Vượt ngưỡng trả 429 `RATE_LIMITED` với `Retry-After`. Mức ngưỡng chỉnh qua cấu hình.
  - IP lấy từ `request.getRemoteAddr()`. Khi chạy sau proxy thì bật `server.forward-headers-strategy=framework` (ghi trong quickstart). Demo trên laptop không có proxy.
- **Rationale**: chạy một instance (R-06 của 001) nên bộ đếm trong bộ nhớ là đủ; constitution III cấm thêm cache phân tán.
- **Alternatives**:
  - Bucket4j: thêm phụ thuộc mà không cần.
  - Đếm trong DB: chậm hơn, lại tốn ghi cho cả lượt bị từ chối.
- **Ngưỡng kích hoạt**: chạy > 1 instance thì phải chuyển sang bộ đếm dùng chung, ghi vào Complexity Tracking (đã có trong plan 001).

## R-06 Kết quả test thử và hồ sơ năng lực (RE §10.6)

- **Decision**:
  - **Không** ghi vào `proficiency_assessment`. Kết quả nằm ở bảng của lượt làm (`test_attempt`, `test_attempt_skill`) trong cùng module `learning`.
  - `ProficiencyService.profile` trả thêm khối `preliminary` (kết quả test đầu vào gần nhất đã nộp, mức CEFR theo kỹ năng, ngày làm).
  - Hồ sơ chính thức vẫn là bản `proficiency_assessment` mới nhất.
  - Giáo viên phụ trách đọc được khối `preliminary` theo quyền hiện có (`isAssigned`).
- **Rationale**: không phải nới NOT NULL cho 5 kỹ năng, không cần `assessed_by` giả, không có rủi ro đè kết quả chính thức (FR-S19). Hai bảng cùng module nên không vi phạm ranh giới module.
- **Alternatives**: thêm type `PRELIMINARY` vào `proficiency_assessment`. Phải sửa CHECK, NOT NULL và logic "bản hiện tại"; dễ sai.

## R-07 Công nợ của ghi danh tự đăng ký (RE §10.7)

> **Bổ sung 2026-11-25**: ghi danh tự đăng ký nhận giáo viên hiện tại của học viên nếu có (R-22).


- **Decision**:
  - Giữ hành vi hiện có: tạo ghi danh thì tạo `Receivable` ngay.
  - Học viên tự hủy (khi còn `PENDING_PAYMENT`) thì ghi danh chuyển `CANCELLED` và tự bị loại khỏi tổng công nợ, theo `findCancelledIds` của 001.
  - Báo cáo công nợ hiển thị cột nguồn để giáo vụ phân biệt.
- **Rationale**: không đổi nghiệp vụ tài chính đã kiểm (SC-007 của 001). Ghi danh tự đăng ký là ghi danh thật ở trạng thái chờ thanh toán (FR-S22).

## R-08 Danh sách gói cho học viên tiềm năng (RE §10.8)

- **Decision**:
  - Thêm cột `package.open_for_self_enrollment BOOLEAN NOT NULL DEFAULT false`.
  - Thêm endpoint `GET /api/v1/offerings`, quyền STUDENT, trả các gói `ACTIVE` và đang mở bán, kèm tên khóa, số buổi, thời lượng, thời hạn, giá.
  - Không đổi `GET /packages`.
  - Hướng dẫn thanh toán thủ công lấy từ `app.enrollment.payment-instructions` (văn bản cấu hình, FR-S22).
- **Rationale**: tách quyền rõ ràng; không phải sửa logic hiển thị giá theo vai trò của `GET /packages`.

## R-09 Tài khoản chưa xác thực bỏ dở (RE §10.9)

- **Decision**: không có job dọn (YAGNI).
  - Đăng ký lại cùng email khi tài khoản đang `PENDING_EMAIL_VERIFICATION` thì cập nhật họ tên, ngày sinh, mật khẩu và gửi link mới. Phản hồi vẫn giống mọi trường hợp khác.
  - Tài khoản chưa xác thực vẫn xử lý được qua yêu cầu xóa dữ liệu (FR-031).
- **Rationale**: spec không yêu cầu; constitution V ưu tiên không xóa cứng.
- **Ghi lại để cân nhắc GĐ2**: tự ẩn danh hóa tài khoản chưa xác thực sau 30 ngày.

## R-10 Giáo vụ tạo trùng email người tự đăng ký (RE §10.10)

- **Decision**:
  - `POST /users` vẫn trả 409 `EMAIL_TAKEN`, nhưng problem detail có thêm `existingUserId`. Chỉ ADMIN gọi được endpoint này, nên không có vấn đề lộ email.
  - FE hiện link "Mở hồ sơ hiện có".

## R-11 Thông báo cho giáo vụ (RE §10.11)

- **Decision**: thêm event public, notification nghe theo mẫu hiện có (`findAdmins()`). Danh sách và payload chuẩn nằm ở [contracts/events-and-ports.md](./contracts/events-and-ports.md) (nguồn duy nhất; nfr P-4).
- **SC-S08 (≤ 1 phút)**: listener chạy bất đồng bộ ngay sau commit. Kiểm bằng IT: tạo yêu cầu tư vấn, rồi trong ≤ 5 giây có bản ghi `notification` cho mọi ADMIN.

## R-12 Đồng hồ làm bài, tự nộp, chống lộ đáp án

- **Decision**:
  - Lượt làm lưu `started_at` và `deadline_at`, tính theo thời gian server.
  - Mọi lần lưu câu trả lời sau `deadline_at + 30 giây` (khoảng ân hạn cho độ trễ mạng) đều bị từ chối.
  - Job `@Scheduled` + ShedLock chạy mỗi phút, tự nộp các lượt có `now > deadline_at + 30 giây` (chờ hết khoảng ân hạn; nfr P-3). Khi người làm mở lại một lượt đã quá hạn thì tự nộp ngay.
  - Bài làm gửi xuống client là DTO "đề cho người làm": không có đáp án đúng, giải thích hay hướng dẫn chấm. Đáp án chỉ trả sau khi chấm xong, và chỉ khi lần giao cho phép (FR-S20, FR-S25). Test đầu vào thì không bao giờ trả đáp án.
  - Lưu câu trả lời theo kiểu upsert từng câu (`PUT /attempts/{id}/answers/{questionId}`), FE debounce 1 giây.
- **Rationale**: SC-S05 và SC-S06. Đồng hồ không phụ thuộc máy người làm (FR-S16).

## R-13 Phiên bản bài kiểm tra

- **Decision**:
  - Nội dung bài (phần, nhóm, câu, lựa chọn) lưu theo `test_version`. Bản nháp là một `test_version` có `published_at IS NULL`.
  - Xuất bản thì đóng băng bản đó. Sửa bài đã xuất bản thì sao chép sang bản nháp mới, lần xuất bản sau mới thay bản hiện hành.
  - Lượt làm tham chiếu `test_version_id`.
  - Câu hỏi dùng bảng quan hệ (không lưu JSON blob), để chấm điểm và thống kê truy vấn được (FR-028 của 001).
- **Rationale**: FR-S14. Sao chép khi sửa đơn giản hơn so sánh khác biệt.

## R-14 Chấm điểm và quy đổi

> **Sửa 2026-11-25**: bài test đầu vào tính mức theo nhãn câu (R-20). Bảng ngưỡng % dưới đây chỉ còn là cách tính dự phòng cho bài Dạy học chưa gán mức.


- **Decision**: chấm theo FR-S10.
  - Điểm câu là số thập phân `NUMERIC(6,2)`.
  - Mức CEFR của mỗi kỹ năng tính bằng `round(đạt/tối đa × 100, 2)` đối chiếu bảng ngưỡng của phiên bản bài. Bảng ngưỡng lưu ở `test_version.cefr_bands` dạng 5 cận dưới (A2, B1, B2, C1, C2), mặc định 20/40/60/75/90.
  - Bài được giao: tổng điểm quy về thang 0–10 làm tròn 0,1 theo kiểu `HALF_UP`.
  - Logic chấm là hàm thuần (`TestScoring`) và được test đơn vị trước (constitution IV).

## R-15 Trình soạn kéo thả (FE)

- **Decision**: thêm `@dnd-kit/core` và `@dnd-kit/sortable` (MIT, đang bảo trì, hợp React 19) cho sắp xếp câu và lựa chọn. Có nút lên/xuống thay thế để dùng bằng bàn phím. Tự lưu nháp bằng debounce 1,5 giây kèm chỉ báo "Đã lưu".
- **Rationale**: kéo thả HTML5 thuần không chạy trên cảm ứng và khó làm cho người dùng bàn phím.
- **Alternatives**: chỉ dùng nút lên/xuống. Không đạt yêu cầu "thân thiện" mà người dùng nêu.

## R-16 Ai chấm câu tự luận của test đầu vào (FR-S18)

- **Decision**:
  - Mặc định giáo vụ chấm.
  - Giáo vụ giao được lượt làm cho một giáo viên chấm (`grader_id`). Giáo viên đó chỉ thấy lượt làm được giao chấm, không thấy dữ liệu khác của người làm.
  - Lượt làm chuyển `COMPLETED` khi mọi câu tự luận đã có điểm.

## R-17 Bổ sung sau bước stories (spec Session M-1…M-21)

- **M-5**: đăng ký trùng email của tài khoản đang hoạt động thì phát event `SignupAttemptOnExistingAccount(userId)`. Notification gửi email "có người vừa đăng ký bằng email của bạn", dedupe tối đa 1 lần mỗi giờ. Phản hồi HTTP không đổi.
- **M-13**: bảng `test_attempt_play(attempt_id, group_id, plays)`. Endpoint `POST /attempts/{id}/groups/{groupId}/play` tăng đếm; vượt `max_plays` thì trả 409 `PLAY_LIMIT_REACHED`, FE khóa nút phát. Bản thân luồng tải âm thanh không chặn theo lần phát, vì Range request khiến việc đếm theo lần tải không chính xác. Cách này đủ cho test sơ bộ.
- **M-20**: `test_attempt.overall_cefr` tính từ tổng điểm các câu đã chấm. *(Thay bởi R-20 ngày 2026-11-25: mức tổng tính theo cùng quy tắc mức-theo-câu trên mọi câu đã chấm.)*
- **M-2**: kiểm ở `POST /test-assignments`: `revealAnswers=true` chỉ hợp lệ khi `purpose=TEACHING`, ngược lại trả 422 `REVEAL_NOT_ALLOWED`.

## R-18 Bổ sung sau bước NFR (aidlc/nfr.md §4)

- **P-6**: FE giữ hàng đợi câu trả lời chưa lưu trong bộ nhớ và `sessionStorage` (bọc try/catch). Mất mạng thì hiện "Chưa lưu, đang thử lại"; có mạng lại thì gửi lần lượt. Nộp bài chỉ thực hiện sau khi hàng đợi rỗng hoặc đã hết giờ.
- **P-7**: `RateLimiter` giới hạn tối đa 100.000 khóa, dọn các khóa hết hạn mỗi 5 phút. Đầy thì xóa khóa cũ nhất (LRU), không chặn người dùng.
- **P-8**: thêm kịch bản k6 `perf/placement-attempt.js` (bắt đầu lượt, lưu 60 câu, nộp).
- **P-9**: mỗi unit dùng dải số migration riêng `V2026111912{10,20,30,40,50}__*`, theo `aidlc/unit-of-work.md`.
- **P-10**: `GET /test-media/{id}` trả `X-Content-Type-Options: nosniff`, `Content-Disposition: inline`, `Cache-Control: private, no-store`.

## R-19 Phát âm thanh có xác thực (review U1, F1)

- **Decision**: FE tải `GET /test-media/{id}` bằng `fetch` kèm header `Authorization` (qua client API có sẵn, tự refresh token), tạo `URL.createObjectURL(blob)` cho thẻ `<audio>`, rồi thu hồi URL khi rời trang. Backend giữ xác thực Bearer như mọi endpoint khác.
- **Rationale**: tệp ≤ 20 MB, số người nghe đồng thời nhỏ; không cần cơ chế URL ký riêng (YAGNI). Tua vẫn chạy được vì blob đã nằm trọn trong bộ nhớ.
- **Alternatives**: URL ký ngắn hạn (HMAC + hạn dùng) để `<audio>` stream trực tiếp. Để GĐ2 nếu tệp lớn hơn hoặc dùng S3 presigned.
- **Rủi ro ghi nhận (review U1, F5)**: khi đầy, LRU cho phép kẻ tấn công đẩy khóa của chính họ ra khỏi bộ nhớ để reset bộ đếm. Chấp nhận ở quy mô 1 instance; trần 100.000 khóa khiến việc này cần rất nhiều request, và đã có giới hạn theo email.

## R-20 Chẩn đoán theo nhãn câu hỏi, không dùng AI (FR-S17, FR-S29, FR-S31) — 2026-11-25

- **Decision**:
  - Mỗi câu có `level` (A1…C2), `knowledge` (`GRAMMAR` | `VOCAB` | `COMPREHENSION`) và ≥ 1 chủ đề từ danh mục `test_topic` do giáo vụ quản lý. Bắt buộc khi xuất bản bài PLACEMENT/BOTH.
  - **Mức kỹ năng** (và mức tổng): duyệt các mức từ A1 lên; người làm "đạt" một mức khi tỷ lệ điểm đạt trên các câu đã chấm ở mức đó ≥ `app.placement.diagnosis.level-pass-ratio` (mặc định 0,70) **và** đã đạt mọi mức thấp hơn có câu. Mức không có câu thì bỏ qua. Không đạt A1 → `BELOW_A1`. Tự luận chưa chấm → kỹ năng `pending`.
  - **Theo loại kiến thức**: điểm đạt/tối đa theo `knowledge`.
  - **Chủ đề yếu**: chủ đề có ≥ `min-questions` (mặc định 2) câu đã chấm và tỷ lệ sai ≥ `weak-topic-ratio` (mặc định 0,50); sắp giảm dần theo tỷ lệ sai. Câu nhiều chủ đề tính cho mọi chủ đề của nó.
  - Toàn bộ là hàm thuần `Diagnosis` (cạnh `TestScoring`, `BigDecimal`), test trước (constitution IV).
  - Kết quả lưu có cấu trúc (`test_attempt_knowledge`, `test_attempt_topic`, `test_attempt.vocab_level`) để feature 003 sinh lộ trình.
- **Rationale**: chi phí 0, giải thích được ("sai 3/4 câu giới từ"), không phụ thuộc dịch vụ ngoài; đúng ý giảng viên (biết yếu ngữ pháp hay từ vựng, yếu chủ đề nào).
- **Alternatives**: gọi API mô hình ngôn ngữ (tốn token, kết quả khó kiểm); IRT/Rasch (cần dữ liệu hiệu chỉnh, chưa có).

## R-21 Đánh dấu từ không hiểu và mức từ vựng (FR-S30, FR-S31c) — 2026-11-25

- **Decision**:
  - Danh sách từ phân mức: **CEFR-J Vocabulary Profile** (A1–B2, miễn phí kể cả thương mại khi ghi nguồn; xác nhận lại điều khoản ở cefr-j.org trước khi lên bản thật). Nạp vào bảng `vocab_word(word, cefr, source)` bằng migration dữ liệu (CSV trong `resources/db/data/`), khóa là dạng viết thường; tra theo từ gốc đơn giản (bỏ đuôi `s`, `es`, `ed`, `ing` khi không thấy nguyên dạng).
  - FE tách từ trong nội dung câu, lựa chọn, đoạn đọc; người làm chạm để đánh dấu/bỏ đánh dấu. Gọi `PUT /attempts/{id}/questions/{questionId}/unknown-words` (gửi cả danh sách của một câu, idempotent). Cho phép khi lượt `IN_PROGRESS` **và** sau khi nộp; từ chối khi học viên đã ẩn danh hóa.
  - Từ không có trong danh sách = `ABOVE_B2`.
  - **Mức từ vựng**: với các từ đã hiển thị trong bài (tính từ nội dung phiên bản), mức cao nhất mà tỷ lệ từ **không** bị đánh dấu ≥ `vocab-known-ratio` (mặc định 0,90) ở mức đó và mọi mức thấp hơn; hiển thị song song với tỷ lệ đúng câu `VOCAB` (không trộn).
  - Đánh dấu sau khi nộp thì tính lại `vocab_level`.
- **Rationale**: không lộ đáp án (chỉ nhận từ, không trả đúng/sai); dữ liệu nhỏ, tra trong DB.
- **Rủi ro**: người làm đánh dấu thiếu → mức từ vựng cao hơn thực tế; giảm bằng việc hiện song song tỷ lệ đúng câu `VOCAB`.

## R-22 Một học viên một giáo viên (FR-S32, FR-006 của 001) — 2026-11-25

- **Decision**:
  - Giữ `enrollment.teacher_id`, thêm bất biến ở service: mọi ghi danh chưa hủy của một học viên cùng `teacher_id` (hoặc cùng null khi chưa phân công).
  - `EnrollmentService.create` (giáo vụ) và `SelfEnrollmentService.create` lấy giáo viên hiện tại của học viên; giáo vụ chỉ chọn giáo viên khi học viên chưa có. `teacherId` khác giáo viên hiện tại → 409 `TEACHER_MISMATCH`.
  - `PUT /students/{id}/teacher` đổi cho mọi ghi danh chưa hủy trong một giao dịch, ghi `teacher_assignment_history` và phát `TeacherReassigned` cho từng ghi danh (giữ hành vi hủy buổi tương lai của 001). `PUT /enrollments/{id}/teacher` giữ đường dẫn cũ nhưng chuyển sang đổi theo học viên.
  - Chống song song: khóa dòng `student_profile` của học viên (`PESSIMISTIC_WRITE`) khi tạo ghi danh hoặc đổi giáo viên.
  - Dữ liệu cũ: migration kiểm học viên có > 1 giáo viên trên ghi danh chưa hủy; nếu có thì dừng migration với thông báo rõ để xử lý tay (seed demo không có).
- **Rationale**: ít đổi schema nhất, không phá báo cáo/scheduling đang đọc `enrollment.teacher_id`.

## R-23 Link phòng họp ngoài (FR-012 của 001) — 2026-11-25

- **Decision**: `teacher_profile.meeting_url VARCHAR(500)` (chỉ `https://`), giáo viên tự sửa ở hồ sơ, giáo vụ sửa được. Adapter `ExternalLinkVideoRoomProvider` (`app.providers.video=external-link`) trả `JoinInfo{kind=EXTERNAL, url}`; LiveKit giữ là `livekit` (`kind=EMBEDDED`). Kiểm khung giờ và người tham gia giữ nguyên ở `JoinService`. FE: `EXTERNAL` → mở thẻ mới; chưa có link → 409 `MEETING_URL_MISSING`.
- **Rationale**: chi phí video 0 (Meet 1–1 miễn phí tới 24 giờ); giữ đúng port của constitution II.
- **Rủi ro**: link cố định có thể bị chia sẻ; giáo viên là người duyệt vào phòng.

## R-24 Deploy thật (constitution 1.1.0) — 2026-11-25

- **Decision**: một VPS Việt Nam 4 GB, `deploy/docker-compose.prod.yml` + `deploy.sh`; FE và API cùng domain qua Caddy; Brevo SMTP; video `external-link`; sao lưu DB + `data/files` lên R2. **Bắt buộc** `server.forward-headers-strategy=framework` khi chạy sau Caddy, nếu không mọi người dùng chung IP proxy và rate limit (R-05) chặn cả hệ thống. Không bật `demo-seed` trên bản công khai (hoặc đổi mật khẩu ngay).
- **Kiểm chứng**: k6 200 người dùng ảo trên web/API sau deploy (NFR-SCAL-01).
