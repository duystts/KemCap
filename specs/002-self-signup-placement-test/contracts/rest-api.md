# REST API Contract — 002 (bổ sung cho 001)

Quy ước giống `specs/001-personalized-english-tutoring/contracts/rest-api.md`: base `/api/v1`, Problem Details kèm `code`, quyền **A/T/S/Any/public**.
**S\*** = học viên, kể cả học viên tiềm năng (STUDENT `ACTIVE` chưa có ghi danh). Mọi endpoint mới phải có mặt trong `AuthorizationMatrixIT`.

---

## identity

| Method | Path | Quyền | Mô tả | FR |
|---|---|---|---|---|
| POST | `/auth/register` | public | Body `{fullName, email, dateOfBirth, password, phone?, acceptedPolicyVersion, timezone}`. **Luôn 202** khi định dạng hợp lệ (email mới, email đang chờ xác thực, hay email đã tồn tại đều cùng phản hồi). 400 khi dữ liệu sai, 429 `RATE_LIMITED`. | FR-S01–S03 |
| POST | `/auth/verify-email` | public | Body `{token}` → `{status: "ACTIVE" \| "AWAITING_GUARDIAN_CONSENT"}`. Lỗi 410 `TOKEN_INVALID` khi hết hạn, đã dùng hoặc sai. | FR-S02, FR-S04 |
| POST | `/auth/resend-verification` | public | Body `{email}` → luôn 202; 429 `RATE_LIMITED` | FR-S02, FR-S03 |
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
| GET | `/me/student-status` | S\* | `{prospect, pendingSelfEnrollmentId}`: `prospect` = chưa có ghi danh nào từng được kích hoạt (R-01, M-1) | FR-S05 |
| GET | `/offerings` | S\* | Các gói đang `ACTIVE` và mở bán: `{packageId, courseName, packageName, sessions, sessionMinutes, validityDays, priceVnd}` | FR-S24 |
| GET | `/offerings/payment-instructions` | S\* | `{text}` lấy từ cấu hình | FR-S22 |
| POST | `/me/enrollments` | S\* | Body `{packageId}` → 201 `EnrollmentDto` (`PENDING_PAYMENT`, `teacherId: null`, `source: SELF`). Lỗi: 409 `SELF_ENROLLMENT_PENDING_EXISTS`, 422 `PACKAGE_NOT_OPEN` | FR-S22 |
| POST | `/me/enrollments/{id}/cancel` | S\* | Chỉ ghi danh của mình, `source=SELF`, `PENDING_PAYMENT`; 409 `ENROLLMENT_NOT_CANCELLABLE` | FR-S23 |
| PUT | `/packages/{id}` | A | **Sửa**: thêm `openForSelfEnrollment` | FR-S24 |
| GET | `/enrollments?source=&teacherMissing=true` | A | **Sửa**: thêm bộ lọc | FR-S22 |
| PUT | `/enrollments/{id}/teacher` | A | **Sửa**: cho phân công lần đầu khi `teacherId` đang null | FR-S23 |
| POST | `/consultation-requests` | S\* | Body `{phone, preferredTime?, note?}` → 201; 409 `CONSULTATION_OPEN_EXISTS` | FR-S21 |
| GET | `/me/consultation-requests` | S\* | Yêu cầu của mình | FR-S21 |
| GET | `/consultation-requests?status=` | A | Danh sách, mỗi dòng kèm tên, email, số điện thoại. FE hiện kết quả test qua `GET /students/{id}/proficiency` (tránh vòng catalog → learning) | FR-S21 |
| PATCH | `/consultation-requests/{id}` | A | Body `{status: CONTACTED\|CLOSED, handlerNote?}` | FR-S21 |

Lỗi kích hoạt: `POST /payments` cho ghi danh chưa có giáo viên trả 409 `ENROLLMENT_TEACHER_REQUIRED` (FR-S23).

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
| POST | `/tests/{id}/duplicate` | A, T | Bài nháp mới. T nhân bản được bài thư viện thành bài riêng. | FR-S07 |
| DELETE | `/tests/{id}` | A, T (chủ) | Chỉ khi chưa từng xuất bản | |
| POST | `/tests/{id}/preview` | A, T (chủ) | Trả đề cho người làm (không có đáp án) của bản nháp; chấm thử trên client bằng `POST /tests/{id}/preview/score` mà không lưu gì | FR-S11 |
| POST | `/tests/{id}/preview/score` | A, T (chủ) | Body `{answers:[{questionId, selectedOptionIds?, textAnswer?}]}` → kết quả chấm thử (trắc nghiệm), không lưu (nfr P-5) | FR-S11 |
| POST | `/test-media` | A, T | multipart `file` (mp3/m4a/wav/webm ≤ 20 MB) → `{assetId, contentType, sizeBytes}`; 422 `FILE_TYPE_NOT_ALLOWED`, 413 `FILE_TOO_LARGE` | FR-S13 |
| GET | `/test-media/{assetId}` | Any có quyền | Stream âm thanh, hỗ trợ Range. Quyền: người soạn hoặc A, hoặc người có lượt làm/lần giao thuộc phiên bản dùng asset này. | FR-S13 |
| GET | `/placement/setting` | A | `{testId, testTitle}` | FR-S15 |
| PUT | `/placement/setting` | A | Body `{testId}` (null để bỏ chọn); bài phải thuộc thư viện (`LIBRARY`), đã xuất bản và purpose có PLACEMENT (review U3 F1) | FR-S15 |
| POST | `/students/{id}/placement-retake` | A | Cho làm lại sớm | FR-S15 |

## learning — làm bài

| Method | Path | Quyền | Mô tả | FR |
|---|---|---|---|---|
| GET | `/placement` | S\* | `{available, testTitle, durationMinutes, questionCount, canStart, nextAllowedAt, lastAttemptId, inProgressAttemptId}` | FR-S15 |
| POST | `/placement/attempts` | S\* | Bắt đầu, hoặc trả lượt đang mở. 409 `RETAKE_NOT_YET` kèm `nextAllowedAt`, 404 `PLACEMENT_UNAVAILABLE` | FR-S15, FR-S16 |
| GET | `/attempts/{id}` | S (chủ), A, T (grader hoặc phụ trách) | Với chủ khi lượt còn mở: đề cho người làm, câu trả lời đã lưu, `deadlineAt`, `serverNow`. Khi đã nộp: kết quả (xem bên dưới). | FR-S16, FR-S20 |
| PUT | `/attempts/{id}/answers/{questionId}` | S (chủ) | Body `{selectedOptionIds?, textAnswer?}`; 409 `ATTEMPT_CLOSED` khi đã nộp hoặc quá `deadline + 30 giây` | FR-S16 |
| POST | `/attempts/{id}/submit` | S (chủ) | Chấm câu trắc nghiệm ngay, trả kết quả | FR-S10, FR-S17 |
| POST | `/attempts/{id}/groups/{groupId}/play` | S (chủ) | Tăng số lần nghe → `{plays, maxPlays}`; 409 `PLAY_LIMIT_REACHED` | FR-S09(d) |
| POST | `/attempts/{id}/audio-issue` | S (chủ) | Báo lỗi âm thanh | edge case |
| GET | `/me/attempts?source=` | S | Lịch sử lượt làm của mình | |
| GET | `/me/test-assignments` | S | Bài được giao | FR-S25 |

Kết quả cho người làm: `{status, submittedAt, late, skills:[{skill, earned, max, pending, cefr}], overallCefr, score, maxScore, score10, answers:[{questionId, yourAnswer, points, graderComment, correctOptionIds?, explanation?}]}`. `correctOptionIds` và `explanation` **chỉ** có khi `source=ASSIGNMENT` và lần giao có `revealAnswers=true` và lượt làm đã `COMPLETED`.

## learning — chấm và giao bài

| Method | Path | Quyền | Mô tả | FR |
|---|---|---|---|---|
| GET | `/grading/attempts?status=AWAITING_GRADING&source=` | A, T | A thấy tất cả. T thấy lượt mình được giao chấm và lượt của bài mình giao cho học viên mình phụ trách. | FR-S18 |
| PUT | `/attempts/{id}/grader` | A | Body `{teacherId}` giao chấm lượt làm test đầu vào | FR-S18 (R-16) |
| PUT | `/attempts/{id}/answers/{questionId}/grade` | A, T (grader hoặc phụ trách) | Body `{points, comment?}`; `0 ≤ points ≤ điểm của câu`. Chấm xong câu cuối thì lượt làm chuyển `COMPLETED` và phát event. | FR-S18, FR-S26 |
| POST | `/test-assignments` | A, T | Body `{testId, studentId, dueAt?, revealAnswers}`; 422 `REVEAL_NOT_ALLOWED` khi `revealAnswers=true` mà purpose khác TEACHING. T chỉ giao cho học viên mình phụ trách; trái quyền thì trả 404. | FR-S25 |
| GET | `/test-assignments?studentId=` | A, T (phụ trách) | | FR-S25 |
| DELETE | `/test-assignments/{id}` | A, người giao | Hủy khi chưa có lượt làm | |
| POST | `/test-assignments/{id}/attempts` | S (chủ) | Bắt đầu, hoặc trả lượt đang có | FR-S25 |
| GET | `/students/{id}/proficiency` | A, T, S | **Sửa**: thêm khối `preliminary: {attemptId, submittedAt, skills:[{skill, cefr, pending}]}` | FR-S19 |
| GET | `/students/{id}/progress` | A, T, S | **Sửa**: thêm `testResults:[{assignmentId, title, submittedAt, score10, late}]` | FR-S26 |

## Mã lỗi mới

`RATE_LIMITED` (429) · `EMAIL_NOT_VERIFIED` (403) · `GUARDIAN_CONSENT_PENDING` (403) · `TOKEN_INVALID` (410) · `SELF_ENROLLMENT_PENDING_EXISTS` · `PACKAGE_NOT_OPEN` · `ENROLLMENT_NOT_CANCELLABLE` · `ENROLLMENT_TEACHER_REQUIRED` · `CONSULTATION_OPEN_EXISTS` · `TEST_INVALID` · `TEST_NOT_EDITABLE` · `FILE_TYPE_NOT_ALLOWED` · `FILE_TOO_LARGE` · `PLACEMENT_UNAVAILABLE` · `RETAKE_NOT_YET` · `ATTEMPT_CLOSED` · `POINTS_OUT_OF_RANGE` · `PLAY_LIMIT_REACHED` · `REVEAL_NOT_ALLOWED`
