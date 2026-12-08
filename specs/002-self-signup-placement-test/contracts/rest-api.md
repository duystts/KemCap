# REST API Contract — 002 (bổ sung cho 001)

Quy ước giống `specs/001-personalized-english-tutoring/contracts/rest-api.md`: base `/api/v1`, Problem Details kèm `code`, quyền **A/T/S/Any/public**.
**S\*** = học viên, kể cả học viên tiềm năng (STUDENT `ACTIVE` chưa có ghi danh). Mọi endpoint mới phải có mặt trong `AuthorizationMatrixIT`.

---

## identity

| Method | Path | Quyền | Mô tả | FR |
|---|---|---|---|---|
| POST | `/auth/register` | public | Body `{fullName, email, dateOfBirth, password, phone?, acceptedPolicyVersion, timezone}`. **Luôn 202** khi định dạng hợp lệ (email mới, email đang chờ xác thực, hay email đã tồn tại đều cùng phản hồi). 400 khi dữ liệu sai, 429 `RATE_LIMITED`. | FR-S01–S03 |
| POST | `/auth/verify-email` | public | Body `{token}` → `{status: "ACTIVE" \| "AWAITING_GUARDIAN_CONSENT"}`. Lỗi 410 `TOKEN_INVALID` khi hết hạn, đã dùng hoặc sai. | FR-S02, FR-S04 |
| POST | `/auth/resend-verification` | public | Body `{email}` → luôn 202; 429 `RATE_LIMITED` khi vượt giới hạn theo IP (`resend-per-ip-hour`, kiểm trước khi tra DB) hoặc theo email (bộ đếm chung với `/auth/register`, `resend-per-email-hour`) | FR-S02, FR-S03 |
| POST | `/auth/login` | public | **Sửa**: mật khẩu đúng nhưng tài khoản chưa `ACTIVE` thì trả 403 `EMAIL_NOT_VERIFIED` hoặc `GUARDIAN_CONSENT_PENDING`; mật khẩu sai trả lỗi chung như cũ. | FR-S04 |
| POST | `/auth/forgot-password` | public | **Sửa**: thêm rate limit (R-05) | FR-S03 |
| POST | `/auth/login` (rate limit) | public | Vượt ngưỡng (R-05) → 429 `RATE_LIMITED` | NFR-SEC-06 (001) |
| GET | `/me` | Any | **Sửa**: thêm `signupSource` | FR-S05 |
| GET | `/users?source=SELF\|ADMIN` | A | **Sửa**: thêm bộ lọc nguồn; `status` nhận thêm `PENDING_EMAIL_VERIFICATION` | FR-S06 |
| POST | `/users` | A | **Sửa**: 409 `EMAIL_TAKEN` có thêm `existingUserId` | edge case |
| PUT | `/students/{id}/guardian-consent` | A | **Sửa hành vi**: với tài khoản `SELF` thì chuyển sang `ACTIVE` và báo người dùng; không gửi lời mời. | FR-S04 |

## catalog

| Method | Path | Quyền | Mô tả | FR |
|---|---|---|---|---|
| GET | `/me/student-status` | S\* | `{prospect, pendingSelfEnrollmentId, pendingPackageName}`: `prospect` = chưa có ghi danh nào từng được kích hoạt (R-01, M-1); `pendingPackageName` = tên gói của ghi danh tự đăng ký đang chờ (vẫn có khi gói đã thôi mở bán; review U7 F11), null khi không có | FR-S05 |
| GET | `/students/enrollment-flags` | A | `[{studentId, prospect, learning}]` cho bộ lọc "Tiềm năng" / "Đang học" ở danh sách học viên. Chỉ gồm học viên từng có ghi danh được kích hoạt (`prospect: false`); học viên không có trong danh sách là tiềm năng. `learning` = đang có ghi danh `ACTIVE`. Catalog tính, FE ghép với `GET /users` (identity không gọi catalog, T244) | FR-S06 |
| GET | `/offerings` | S\* | Các gói đang `ACTIVE` và mở bán (khóa học cũng `ACTIVE`): `{packageId, courseId, courseName, packageName, sessions, sessionMinutes, validityDays, priceVnd}` | FR-S24 |
| GET | `/offerings/payment-instructions` | S\* | `{text}` lấy từ cấu hình | FR-S22 |
| POST | `/me/enrollments` | S\* | Body `{packageId}` → 201 `EnrollmentDto` (`PENDING_PAYMENT`, `teacherId: null`, `source: SELF`). Lỗi: 409 `SELF_ENROLLMENT_PENDING_EXISTS`, 422 `PACKAGE_NOT_OPEN` | FR-S22 |
| POST | `/me/enrollments/{id}/cancel` | S\* | Chỉ ghi danh của mình, `source=SELF`, `PENDING_PAYMENT`; 409 `ENROLLMENT_NOT_CANCELLABLE` | FR-S23 |
| PUT | `/packages/{id}` | A | **Sửa**: thêm `openForSelfEnrollment` (bỏ trống = giữ nguyên); `GET /packages` trả thêm trường này. `POST /packages` cũng nhận `openForSelfEnrollment` (bỏ trống = `false`, gói mới mặc định không mở bán), tạo và mở bán trong cùng một giao dịch (review U7 F8) | FR-S24 |
| GET | `/enrollments?source=&teacherMissing=true` | Mọi vai trò, phạm vi như 001 (T chỉ ghi danh mình phụ trách, S chỉ của mình) | **Sửa**: thêm bộ lọc, chỉ có nghĩa với A (review U7 F12); `EnrollmentDto` thêm `source` (`ADMIN`\|`SELF`), `teacherId` có thể null | FR-S22 |
| PUT | `/enrollments/{id}/teacher` | A | **Sửa**: cho phân công lần đầu khi `teacherId` đang null; `reason` chỉ bắt buộc khi đổi giáo viên (lần đầu bỏ trống được) | FR-S23 |
| POST | `/consultation-requests` | S\* | Body `{phone, preferredTime?, note?}` (`phone` 8–20 ký tự gồm số, dấu cách, `+ - ( ) .`; FE điền sẵn từ `GET /me`) → 201; 409 `CONSULTATION_OPEN_EXISTS` | FR-S21 |
| GET | `/me/consultation-requests` | S\* | Yêu cầu của mình, mới nhất trước: `{id, studentId, phone, preferredTime, note, status, createdAt, handledAt}` (không có ghi chú xử lý nội bộ) | FR-S21 |
| GET | `/consultation-requests?status=&studentId=` | A | Danh sách (cũ nhất trước), lọc tùy chọn theo trạng thái và theo học viên (`studentId`, dùng cho hồ sơ học viên phía giáo vụ; review U7 F3), mỗi dòng `{id, studentId, studentName, studentEmail, phone, preferredTime, note, status, handledBy, handledAt, handlerNote, createdAt}`. FE hiện kết quả test qua `GET /students/{id}/proficiency` (tránh vòng catalog → learning) | FR-S21 |
| PATCH | `/consultation-requests/{id}` | A | Body `{status: CONTACTED\|CLOSED, handlerNote?}`; chỉ `NEW→CONTACTED`, `NEW→CLOSED`, `CONTACTED→CLOSED`, khác → 409 `INVALID_STATE_TRANSITION`; lưu `handledBy`, `handledAt`; `handlerNote` được nối thêm kèm mốc thời gian, không ghi đè (review U7 F7). Khóa dòng khi cập nhật: thao tác trên bản đọc cũ nhận 409, không mở lại yêu cầu đã đóng (review U7 F5) | FR-S21 |

Lỗi kích hoạt: `POST /payments` cho ghi danh chưa có giáo viên hoặc giáo viên phụ trách đã ngừng trả 409 `ENROLLMENT_TEACHER_REQUIRED` (FR-S23, review U7 F2); ghi danh vừa bị hủy (kể cả học viên tự hủy chen giữa) trả 409 `ENROLLMENT_NOT_ACTIVE` (review U7 F1). Cả hai trường hợp không lưu khoản thu.

`GET /receivables` (**sửa**, R-07): mỗi dòng thêm `source` (`ADMIN`\|`SELF`).

`POST /enrollments` (**sửa**, R-22, U7): học viên đang có ghi danh tự đăng ký chưa có giáo viên thì ghi danh đó nhận luôn giáo viên của ghi danh mới (lịch sử `from = NULL`).

## learning — soạn bài

| Method | Path | Quyền | Mô tả | FR |
|---|---|---|---|---|
| GET | `/tests?purpose=&status=&scope=&q=` | A, T | A thấy thư viện và mọi bài riêng. T thấy thư viện đã xuất bản và bài riêng của mình. | FR-S07 |
| POST | `/tests` | A, T | Body `{title, purpose}` → bài nháp kèm bản nháp v1. T luôn tạo `scope=PRIVATE` và không chọn được `PLACEMENT`. | FR-S07 |
| GET | `/tests/{id}` | A, T (chủ; hoặc bài thư viện đã xuất bản) | Metadata và danh sách phiên bản. Giáo viên xem được bài thư viện đã xuất bản để giao hoặc nhân bản (review U3 F2) | |
| GET | `/tests/{id}/draft` | A, T (chủ) | Toàn bộ nội dung bản nháp (kể cả đáp án) cho trình soạn. Nếu chưa có nháp thì tạo nháp từ bản hiện hành (R-13). | FR-S11, FR-S14 |
| PUT | `/tests/{id}/draft` | A, T (chủ) | Lưu cả bản nháp: `{description, durationMinutes, cefrBands, shuffleOptions, groups:[{kind, passage, audioAssetId, maxPlays, questions:[{type, prompt, skill, points, explanation, rubric, wordLimit, options:[{text, correct}]}]}]}`. Thứ tự lấy theo vị trí trong mảng. Có kiểm tối thiểu (kiểu dữ liệu, giới hạn số lựa chọn). Trả `{savedAt, issues:[…]}`. | FR-S09, FR-S11 |
| POST | `/tests/{id}/publish` | A, T (chủ) | 422 `TEST_INVALID` kèm `issues:[{path, code, message}]` khi có lỗi | FR-S12 |
| POST | `/tests/{id}/unpublish` | A, T (chủ) | | FR-S07 |
| POST | `/tests/{id}/duplicate` | A, T | Bài nháp mới. T nhân bản được bài thư viện thành bài riêng. T nhân bản bài mục đích `PLACEMENT` thì bản sao có mục đích `BOTH` (giáo viên không có bài Test đầu vào riêng, T252); A giữ nguyên mục đích. | FR-S07, M-15 |
| DELETE | `/tests/{id}` | A, T (chủ) | Chỉ khi chưa từng xuất bản | |
| POST | `/tests/{id}/preview` | A, T (chủ) | Trả đề cho người làm (không có đáp án) của bản nháp; chấm thử trên client bằng `POST /tests/{id}/preview/score` mà không lưu gì | FR-S11 |
| POST | `/tests/{id}/preview/score` | A, T (chủ) | Body `{answers:[{questionId, selectedOptionIds?, textAnswer?}]}` → kết quả chấm thử (trắc nghiệm), không lưu (nfr P-5). `skills[].cefr` và `overallCefr` tính bằng cùng `Diagnosis` như chấm thật (bài đủ nhãn: theo mức của câu; có thể là `BELOW_A1`) (T248) | FR-S11, FR-S17 |
| POST | `/test-media` | A, T | multipart `file` (mp3/m4a/wav/webm ≤ 20 MB) → `{assetId, contentType, sizeBytes}`; 422 `FILE_TYPE_NOT_ALLOWED`, 413 `FILE_TOO_LARGE` | FR-S13 |
| GET | `/test-media/{assetId}` | Any có quyền | Stream âm thanh, hỗ trợ Range; header `X-Content-Type-Options: nosniff`, `Content-Disposition: inline`, `Cache-Control: private, no-store` (research R-18 P-10). Quyền: người soạn hoặc A, hoặc người có lượt làm thuộc phiên bản dùng asset này (lần giao chưa bắt đầu không cấp quyền, review U8 F5). | FR-S13 |
| GET | `/placement/setting` | A | `{testId, testTitle}` | FR-S15 |
| PUT | `/placement/setting` | A | Body `{testId}` (null để bỏ chọn); bài phải thuộc thư viện (`LIBRARY`), đã xuất bản và purpose có PLACEMENT (review U3 F1) | FR-S15 |
| POST | `/students/{id}/placement-retake` | A | Cho làm lại sớm | FR-S15 |

## learning — làm bài

| Method | Path | Quyền | Mô tả | FR |
|---|---|---|---|---|
| GET | `/placement` | S\* | `{available, testTitle, description, durationMinutes, questionCount, canStart, nextAllowedAt, lastAttemptId, inProgressAttemptId}` | FR-S15 |
| POST | `/placement/attempts` | S\* | Bắt đầu, hoặc trả lượt đang mở. 409 `RETAKE_NOT_YET` kèm `nextAllowedAt`, 404 `PLACEMENT_UNAVAILABLE` | FR-S15, FR-S16 |
| GET | `/attempts/{id}` | S (chủ), A, T (grader hoặc phụ trách) | Với chủ khi lượt còn mở: đề cho người làm, câu trả lời đã lưu, `deadlineAt`, `serverNow`. Khi đã nộp: kết quả (xem bên dưới). | FR-S16, FR-S20 |
| PUT | `/attempts/{id}/answers/{questionId}` | S (chủ) | Body `{selectedOptionIds?, textAnswer?}`; 409 `ATTEMPT_CLOSED` khi đã nộp hoặc quá `deadline + 30 giây` | FR-S16 |
| POST | `/attempts/{id}/submit` | S (chủ) | Chấm câu trắc nghiệm ngay, trả kết quả | FR-S10, FR-S17 |
| POST | `/attempts/{id}/groups/{groupId}/play` | S (chủ) | Tăng số lần nghe → `{plays, maxPlays}`; 409 `PLAY_LIMIT_REACHED` | FR-S09(d) |
| POST | `/attempts/{id}/audio-issue` | S (chủ) | Báo lỗi âm thanh | edge case |
| GET | `/me/attempts?source=` | S | Lịch sử lượt làm của mình | |
| GET | `/me/test-assignments` | S | Bài được giao chưa hủy, mới nhất trước; mỗi phần tử như `TestAssignment` (xem dưới bảng "chấm và giao bài") | FR-S25 |

Kết quả cho người làm: `{status, submittedAt, late, skills:[{skill, earned, max, pending, cefr}], overallCefr, score, maxScore, score10, answers:[{questionId, yourAnswer, points, graderComment, correctOptionIds?, explanation?}]}`. `correctOptionIds` và `explanation` **chỉ** có khi `source=ASSIGNMENT` và lần giao có `revealAnswers=true` và lượt làm đã `COMPLETED`. `points` của câu trắc nghiệm là `null` với lượt `PLACEMENT` và lượt `ASSIGNMENT` của bài có mục đích khác `TEACHING` (bài Cả hai; M-2, review U8 F1); câu tự luận luôn có `points` khi đã chấm. Quy tắc ẩn `points` này **chỉ áp cho chủ lượt**: `result` trong `GradingView` của nhân sự (`GET /attempts/{id}` với A/T, phản hồi `PUT …/grade`) luôn có `points` của mọi câu đã chấm, vẫn không có `correctOptionIds`/`explanation` của test đầu vào (Clarification 2026-11-29, FR-S19, T249). `late` của lượt tự nộp tính theo `min(lúc ghi nhận, deadlineAt)` (review U8 F2).

## learning — chấm và giao bài

| Method | Path | Quyền | Mô tả | FR |
|---|---|---|---|---|
| GET | `/grading/attempts?status=AWAITING_GRADING&source=` | A, T | A thấy tất cả. T thấy lượt mình được giao chấm và lượt `ASSIGNMENT` của học viên mình đang phụ trách (U8: theo FR-S26/S32, người chấm là giáo vụ hoặc giáo viên đang phụ trách; người giao là giáo viên thì cũng là giáo viên phụ trách lúc giao; đổi giáo viên thì giáo viên mới tiếp quản — Clarifications 2026-11-29). | FR-S18 |
| PUT | `/attempts/{id}/grader` | A | Body `{teacherId}` giao chấm lượt làm test đầu vào | FR-S18 (R-16) |
| PUT | `/attempts/{id}/answers/{questionId}/grade` | A, T (grader; với lượt `ASSIGNMENT`: giáo viên đang phụ trách học viên) | Body `{points, comment?}`; `0 ≤ points ≤ điểm của câu`. Chấm xong câu cuối thì lượt làm chuyển `COMPLETED` và phát event. Lượt đã `COMPLETED` vẫn chấm lại được; điểm đổi thì phát `TestAttemptResultUpdated` (T255). | FR-S18, FR-S26 |
| POST | `/test-assignments` | A, T | Body `{testId, studentId, dueAt?, revealAnswers?}` (`revealAnswers` mặc định false) → 201 `TestAssignment`. T chỉ giao cho học viên mình phụ trách và chỉ dùng bài thư viện hoặc bài riêng của mình; trái quyền 404. Bài chưa xuất bản/đã gỡ hoặc purpose `PLACEMENT`, `dueAt` không ở tương lai → 400 `VALIDATION_FAILED`; 422 `REVEAL_NOT_ALLOWED` khi `revealAnswers=true` mà purpose khác TEACHING; học viên đã ẩn danh hóa → 409 `ANONYMIZED`. Ghi phiên bản hiện hành, phát `TestAssigned`. | FR-S25 |
| GET | `/test-assignments?studentId=` | A, T (phụ trách) | Mọi lần giao của học viên, kể cả đã hủy (`cancelledAt`), mới nhất trước | FR-S25 |
| DELETE | `/test-assignments/{id}` | A, người giao khi còn phụ trách | 204; giáo viên không còn phụ trách học viên (đã đổi giáo viên) → 404 (review U8 F3); hủy khi chưa có lượt làm, đã có lượt → 409 `INVALID_STATE_TRANSITION`; hủy lại không đổi gì | |
| POST | `/test-assignments/{id}/attempts` | S (chủ) | Bắt đầu (201) hoặc trả lượt đang mở (200), thân như `AttemptView`; khóa dòng lần giao nên request song song chỉ tạo một lượt. Đề là phiên bản lúc giao (bài gỡ xuất bản sau đó vẫn làm được). Lần giao đã hủy hoặc của người khác → 404. Lượt đã nộp → 409 `ATTEMPT_CLOSED` kèm `attemptId` | FR-S25 |
| GET | `/students/{id}/proficiency` | A, T, S | **Sửa**: thêm khối `preliminary: {attemptId, submittedAt, skills:[{skill, cefr, pending}]}` | FR-S19 |
| GET | `/students/{id}/progress` | A, T, S | **Sửa**: thêm `testResults:[{assignmentId, title, submittedAt, score10, late}]`: chỉ lượt bài được giao đã `COMPLETED`, mới nộp trước | FR-S26 |

`TestAssignment` (U8): `{id, testId, testTitle, versionId, studentId, assignedBy, assignedByName, dueAt, revealAnswers, cancelledAt, createdAt, attemptId, attemptStatus, submittedAt, late, score10}`. Năm trường cuối lấy từ lượt làm của lần giao (null/false khi chưa làm); `score10` null khi còn câu tự luận chờ chấm. Không có đáp án hay hướng dẫn chấm.

## Mã lỗi mới

`RATE_LIMITED` (429) · `EMAIL_NOT_VERIFIED` (403) · `GUARDIAN_CONSENT_PENDING` (403) · `TOKEN_INVALID` (410) · `SELF_ENROLLMENT_PENDING_EXISTS` · `PACKAGE_NOT_OPEN` · `ENROLLMENT_NOT_CANCELLABLE` · `ENROLLMENT_TEACHER_REQUIRED` · `CONSULTATION_OPEN_EXISTS` · `TEST_INVALID` · `TEST_NOT_EDITABLE` · `FILE_TYPE_NOT_ALLOWED` · `FILE_TOO_LARGE` · `PLACEMENT_UNAVAILABLE` · `RETAKE_NOT_YET` · `ATTEMPT_CLOSED` · `POINTS_OUT_OF_RANGE` · `PLAY_LIMIT_REACHED` · `REVEAL_NOT_ALLOWED`

---

## Bổ sung 2026-11-25 (FR-S29–S32, FR-012 của 001)

### learning — nhãn câu hỏi và chủ đề

| Method | Path | Quyền | Mô tả | FR |
|---|---|---|---|---|
| PUT | `/tests/{id}/draft` | A, T (chủ) | **Sửa**: mỗi câu thêm `level` (`A1`…`C2` hoặc null), `knowledge` (`GRAMMAR`\|`VOCAB`\|`COMPREHENSION` hoặc null), `topicIds: UUID[]`. `issues` thêm mã `QUESTION_LEVEL_MISSING`, `QUESTION_KNOWLEDGE_MISSING`, `QUESTION_TOPIC_MISSING` (chỉ bài PLACEMENT/BOTH), `TOPIC_INACTIVE` | FR-S29, FR-S12 |
| GET | `/tests/{id}/draft` | A, T (chủ) | **Sửa**: trả thêm các trường trên | FR-S29 |
| PUT | `/tests/{id}/draft` | A, T (chủ) | **Sửa (T246)**: thêm `title` bắt buộc (cắt khoảng trắng, không rỗng, tối đa 200 ký tự như `POST /tests`; sai → 400 `VALIDATION_FAILED` trường `title`). Lưu là đổi tên bài ngay (tên thuộc bài, không theo phiên bản) | FR-S07, FR-S08 |
| GET | `/tests/{id}/draft` | A, T (chủ) | **Sửa (T246)**: trả thêm `title` (tên hiện tại của bài) | FR-S07 |
| GET | `/test-topics?active=` | A, T | Danh mục chủ đề `{id, name, active}` | FR-S29 |
| POST | `/test-topics` | A | Body `{name}` → 201; trùng tên (không phân biệt hoa thường) → 409 `TOPIC_NAME_TAKEN` | FR-S29 |
| PATCH | `/test-topics/{id}` | A | Body `{name?, active?}`; không có xóa | FR-S29 |

### learning — đánh dấu từ và chẩn đoán

| Method | Path | Quyền | Mô tả | FR |
|---|---|---|---|---|
| PUT | `/attempts/{id}/questions/{questionId}/unknown-words` | S (chủ) | Body `{words: string[]}` (thay cả danh sách của câu đó, tối đa 50 từ, mỗi từ ≤ 64 ký tự) → `{words:[{word, cefr}], vocabLevel}`. Dùng được khi lượt `IN_PROGRESS` và sau khi nộp. Không trả bất kỳ thông tin đúng/sai nào | FR-S30 |
| GET | `/attempts/{id}` | như cũ | **Sửa**: khi lượt còn mở có thêm `unknownWords: {questionId: string[]}` | FR-S30 |

Kết quả cho người làm (**sửa**): `skills[].cefr` và `overallCefr` nhận thêm giá trị `BELOW_A1`; thêm
`diagnosis: {knowledge:[{knowledge, earned, max}], weakTopics:[{topicId, name, wrong, total}], vocabLevel, vocabCorrect: {earned, max} | null, unknownWords:[{word, cefr}]}` với lượt `PLACEMENT`. `vocabCorrect` là null khi bài không có câu loại Từ vựng. `diagnosis` không chứa đáp án đúng.

`GET /students/{id}/proficiency` (**sửa**): khối `preliminary` thêm `weakTopics` và `vocabLevel`.

### catalog — một học viên một giáo viên

| Method | Path | Quyền | Mô tả | FR |
|---|---|---|---|---|
| PUT | `/students/{id}/teacher` | A | Body `{teacherId, reason}` → đổi giáo viên cho mọi ghi danh chưa hủy của học viên (lần đầu thì không cần `reason`); buổi tương lai với giáo viên cũ hủy hệ thống như FR-006 | FR-S32 |
| PUT | `/enrollments/{id}/teacher` | A | **Sửa**: chuyển sang đổi theo học viên của ghi danh đó (giữ để tương thích) | FR-S32 |
| POST | `/enrollments` | A | **Sửa**: `teacherId` tùy chọn khi học viên đã có giáo viên (tự lấy); khác giáo viên hiện tại → 409 `TEACHER_MISMATCH` | FR-S32 |
| POST | `/me/enrollments` | S\* | **Sửa**: `teacherId` = giáo viên hiện tại của học viên nếu có, ngược lại null | FR-S22, FR-S32 |

### catalog + scheduling — link phòng họp (FR-012 của 001)

| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| PUT | `/teachers/{id}/meeting-url` | A, T (chính mình) | Body `{meetingUrl}` (`https://`, ≤ 500 ký tự, hoặc null để xóa); giáo viên khác → 404 |
| GET | `/teachers/{id}` | như 001 | **Sửa**: thêm `meetingUrl` (chỉ A và chính giáo viên đó thấy) |
| POST | `/sessions/{id}/join` | như 001 | **Sửa**: trả `{kind: "EMBEDDED"\|"EXTERNAL", url?, serverUrl?, token?, roomName?}`; với `external-link`: 409 `MEETING_URL_MISSING` khi giáo viên chưa có link |

### Mã lỗi mới (2026-11-25)

`TEACHER_MISMATCH` (409) · `MEETING_URL_MISSING` (409) · `TOPIC_NAME_TAKEN` (409)
