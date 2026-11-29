# Units of Work — Tự đăng ký, test thử trình độ và công cụ soạn bài kiểm tra (002)

**Nguồn**: plan.md, data-model.md, contracts/rest-api.md, contracts/events-and-ports.md, research.md (R-01..R-17),
aidlc/stories.md (47 story), aidlc/nfr.md (48 NFR), aidlc/reverse-engineering.md (RE), constitution v1.0.1 (`const`).
**Stage**: AI-DLC 2.7 + 2.9 (Units Generation + Delivery Planning) · **Ngày**: 2026-11-19 ·
**Trạng thái**: Draft, tự duyệt theo ủy quyền 2026-11-19, chờ người dùng review.

Quy ước:

- Unit = lát cắt build + test + review độc lập, nằm trong ranh giới module của plan.md (Project Structure):
  `shared`, `identity`, `catalog`, `learning`, `billing`, `notification` ở BE; `features/*` ở FE. Không thêm module (R-03).
- **Owner**: **#1 (leader)** cho mọi unit, cả BE lẫn FE (như thực tế ở 001; Claude/agent triển khai theo ủy quyền,
  #1 review). Tách BE và FE thành unit riêng ở hai khối lớn (soạn bài, làm bài) để hai agent chạy song song:
  FE làm trên MSW theo `contracts/rest-api.md`, nối API thật ở cuối bolt.
- **Ước lượng**: ngày-người, thô (±30%). S ≤ 2 · M 3–5 · L 6–8. Không gắn ngày lịch vì 002 chưa có mốc demo.
- Phụ thuộc trong DAG là **phụ thuộc cứng** (unit trước phải Done). Cặp BE/FE cùng bolt chỉ phụ thuộc **hợp đồng**
  (contract đã chốt), không phải phụ thuộc cứng; bước "nối API thật" nằm trong Definition of Done của bolt.
- ID NFR viết tắt bỏ tiền tố `NFR-` (ví dụ `SEC-03` = `NFR-SEC-03`).

---

## Danh sách unit

| Unit | Tên | Mục tiêu (giá trị giao được) | Module / thư mục | User stories | NFR | Owner | Ước lượng |
|------|-----|------------------------------|------------------|--------------|-----|-------|-----------|
| U1 | Nền tảng chung & walking skeleton | Mọi mảnh hạ tầng dùng chung có mặt và chạy thật end-to-end: `forgot-password` bị giới hạn tần suất (429 + `Retry-After`) và FE hiện thông điệp tiếng Việt; port `FileStorage` có 2 adapter; cờ `essential`; 19 mã lỗi; cấu hình mới; khung FE (route, client API, MSW) cho cả feature | BE `shared/storage`, `shared/ratelimit`, `shared/web/ErrorCode`, `GlobalExceptionHandler`, `notification/internal/DispatchService`, `application*.yml`, test `security/AuthorizationMatrixIT` (tái cấu trúc) · FE `app/router.tsx`, `app/AppLayout`, `lib/api/{auth,catalog,tests,types}.ts`, `lib/errorMessages`, `mocks/handlers/*` | S-US1.5 (hạ tầng + `forgot-password`), S-X.1 (khung matrix) | SEC-05, SEC-08 (cấu hình multipart), SEC-10, SEC-11, SEC-12, PORT-01, PORT-02, UX-03, PERF-08, MAINT-01..04, COST-01 | #1 | M (BE 2 + FE 1 = 3) |
| U2 | Tự đăng ký & xác thực email | Người ngoài đăng ký, nhận email, xác thực, đăng nhập thành học viên tiềm năng và thấy trang chào; người dưới 16 tuổi chờ đồng ý người giám hộ; giáo vụ lọc học viên theo nguồn và ghi đồng ý | BE `identity` (`RegistrationService`, `EmailVerificationService`, sửa `AuthService.login`, `GuardianConsentService`, `UserAdminService`, `UserDirectoryImpl.search`), 4 event identity, `notification/internal/IdentityNotificationListener` + 4 template, `catalog` **chỉ** `GET /me/student-status` · FE `features/auth` (Register, VerifyEmail, GuardianPending, Resend, LoginPage), `app/RequireRole.tsx` (nhánh tiềm năng), `features/prospect/ProspectHome`, `features/admin/users` (lọc nguồn, `existingUserId`) | S-US1.1, S-US1.2, S-US1.3, S-US1.4, S-US1.5, S-US1.6, S-US1.7, S-US1.8, S-US1.9 (phần lọc nguồn/trạng thái), S-X.2 (token + dữ liệu đăng ký) | SEC-01, SEC-04, SEC-05, SEC-06, SEC-07, SEC-10, SEC-11, PRIV-01, PRIV-03, PRIV-06, PERF-05 (chờ người giám hộ), PERF-06, REL-08, UX-02, UX-03, UX-04, MAINT-02, MAINT-03 | #1 | M (BE 3 + FE 2 = 5) |
| U3 | Ngân hàng đề — BE soạn bài, phiên bản, âm thanh | API soạn bài đầy đủ: thư viện, nháp, lưu cả bản nháp, kiểm lỗi, xuất bản tạo phiên bản, gỡ xuất bản, nhân bản, xóa bài chưa xuất bản, xem trước/chấm thử, tải và phát âm thanh, đặt bài test đầu vào công khai; seed bài test demo | BE `learning/internal/test/authoring`, `scoring` (`TestScoring`, `CefrBands` — dùng cho chấm thử), `placement` (`PlacementSetting`), `web/TestController`, `TestMediaController`; `learning/internal/seed` | S-US2.1, S-US2.2, S-US2.3, S-US2.4, S-US2.5, S-US2.6, S-US2.7 (API lưu nháp + `issues`), S-US2.8, S-US2.9, S-US2.10, S-US2.11, S-US2.12, S-US2.13, S-US2.14, S-US5.1 (quyền bài riêng) | SEC-01, SEC-02, SEC-03 (preview), SEC-08, SEC-09, REL-01, REL-06, PRIV-06, PERF-03, PERF-04 (draft), PORT-01, MAINT-02, MAINT-03 | #1 | M (BE 4) |
| U4 | Trình soạn — FE | Giáo vụ/giáo viên soạn bài trên giao diện: thư viện, trình soạn kéo thả có tự lưu và hoàn tác, 5 loại câu/nhóm, tải và nghe thử âm thanh, danh sách lỗi xuất bản, xem trước như người làm, cài đặt test đầu vào công khai | FE `features/tests/authoring` (TestLibraryPage, TestEditorPage, QuestionEditors, AudioUploader, PreviewPage), `features/tests/shared/QuestionRenderer` (dùng lại ở U6), `features/admin/placement`; thêm `@dnd-kit` | S-US2.1..S-US2.14 (FE), S-US5.1 (FE) | UX-01, UX-03, UX-05, PERF-08, MAINT-04 | #1 | M (FE 5) |
| U5 | Làm bài, chấm & test đầu vào — BE | Học viên (tiềm năng hoặc đang học) làm test đầu vào: bắt đầu, đồng hồ server, lưu từng câu, đếm lượt nghe, báo lỗi âm thanh, nộp, tự nộp, kết quả CEFR theo kỹ năng + mức tổng, thời hạn làm lại và cho làm lại sớm; giáo vụ giao chấm, chấm tự luận; kết quả sơ bộ trong hồ sơ năng lực; ẩn danh hóa bài làm | BE `learning/internal/test/delivery`, `scoring`, `placement` (retake), `grading`, `jobs/AutoSubmitJob`, `web/AttemptController`, `PlacementController`, `GradingController`; `LearningEvents` (+ `EssayGradingRequested`, `TestAttemptCompleted`); `learning/internal/proficiency/ProficiencyService` (khối `preliminary`); `TestAnonymizationListener`; `notification/internal/LearningNotificationListener` + 2 template | S-US3.1..S-US3.10 (BE), S-X.1 (che đáp án, phạm vi dữ liệu), S-X.2 (bài làm) | SEC-01, SEC-02, SEC-03, SEC-09, PRIV-02, PRIV-03, PRIV-04, PRIV-05, REL-01, REL-02, REL-03 (BE), REL-04, REL-05, REL-08, REL-09, PERF-01, PERF-02, PERF-04, PERF-07, MAINT-02, MAINT-03 | #1 | L (BE 5,5) |
| U6 | Làm bài & chấm — FE | Trang test thử, trang làm bài (đồng hồ theo `serverNow`, hàng đợi lưu chịu mất mạng, nghe có giới hạn, báo lỗi âm thanh), trang kết quả; hàng đợi chấm và trang chấm cho giáo vụ/giáo viên; khối "trình độ sơ bộ" ở trang hồ sơ năng lực | FE `features/tests/taking`, `features/tests/grading`, `features/learning/proficiency` (khối sơ bộ), `features/admin/users` (nút cho làm lại sớm) | S-US3.1..S-US3.10 (FE), S-X.1 AC3-4 (FE không hiển thị đáp án) | REL-02, REL-03, UX-03, UX-04, PERF-03 (`preload`) | #1 | M (FE 3,5) |
| U7 | Tư vấn & tự ghi danh | Học viên gửi yêu cầu tư vấn, xem gói mở bán, tự ghi danh "Chờ thanh toán" kèm hướng dẫn thanh toán, tự hủy; giáo vụ xử lý tư vấn, đánh dấu gói mở bán, phân công giáo viên lần đầu, bị chặn thanh toán khi chưa có giáo viên | BE `catalog/internal/consultation`, `catalog/internal/enrollment` (`SelfEnrollmentService`, `teacher_id` nullable, `assignTeacher` lần đầu), `catalog/internal/course` (cờ mở bán, `OfferingController`), `CatalogEvents` (+3), `catalog/internal/AnonymizationListener`, `billing/internal/PaymentService` (lỗi `ENROLLMENT_TEACHER_REQUIRED` qua `EnrollmentApi`), `notification/internal/CatalogNotificationListener` + 3 template, listener `scheduling` chịu `from = null` · FE `features/prospect` (Offerings, ConsultationForm, SelfEnrollmentCard), `features/admin/consultations`, `features/catalog/packages` (cờ), `features/catalog/enrollments` (lọc) | S-US4.1..S-US4.7, S-US1.9 (xem tư vấn/ghi danh từng người), S-X.2 (tư vấn) | SEC-01, SEC-02, REL-07, REL-08, PRIV-02, PRIV-05, PERF-05, UX-03, UX-04, MAINT-02, MAINT-03 | #1 | L (BE 3 + FE 2,5 = 5,5) |
| U8 | Bài kiểm tra trong dạy học | Giáo viên/giáo vụ giao bài đã xuất bản cho học viên, hạn làm, cho xem đáp án (chỉ bài Dạy học); học viên làm (dùng lại luồng U5/U6), nộp trễ được đánh dấu; người giao chấm tự luận; điểm 0–10 trong trang tiến bộ | BE `learning/internal/test/assignment`, mở rộng `delivery` (nguồn `ASSIGNMENT`, reveal), `grading` (quyền "phụ trách"/người giao), `learning/internal/progress/ProgressService` (`testResults`), `LearningEvents` (+ `TestAssigned`), `LearningNotificationListener` + template `test-assigned` · FE `features/tests/assignment` (AssignTestDialog, MyAssignedTestsPage), `features/learning/progress` | S-US5.2, S-US5.3, S-US5.4, S-US5.5, S-X.2 (hủy lần giao mở) | SEC-01, SEC-02, SEC-03, SEC-09, REL-01, REL-05, REL-08, PRIV-02, PRIV-05, UX-03, MAINT-02, MAINT-03 | #1 | M (BE 2 + FE 2 = 4) |

**Tổng**: BE 19,5 · FE 16 · **35,5 ngày-người** (±30%). Đường găng theo DAG: U1 → U3 → U5 → U8 (BE 2 + 4 + 5,5 + 4 ≈ 15,5 ngày nếu FE chạy song song bằng agent khác).

---

## Dependency DAG

```mermaid
graph LR
  U1[U1 Nền tảng chung] --> U2[U2 Tự đăng ký]
  U1 --> U3[U3 Soạn bài BE]
  U1 --> U4[U4 Trình soạn FE]
  U3 --> U5[U5 Làm bài BE]
  U4 --> U6[U6 Làm bài FE]
  U2 --> U7[U7 Tư vấn & tự ghi danh]
  U5 --> U8[U8 Giao bài dạy học]
  U6 --> U8
  U3 -. hợp đồng, nối API cuối B2 .- U4
  U5 -. hợp đồng, nối API cuối B3 .- U6
```

| Unit | Phụ thuộc cứng | Lý do |
|------|----------------|-------|
| U1 | — | Nền tảng |
| U2 | U1 | `RateLimiter`, mã lỗi `EMAIL_NOT_VERIFIED`/`TOKEN_INVALID`/`RATE_LIMITED`, cờ `essential` trong `DispatchService`, route `/register`, `/verify-email` đã đăng ký sẵn |
| U3 | U1 | `FileStorage` + cấu hình multipart, mã lỗi `TEST_INVALID`/`FILE_*`, khung matrix |
| U4 | U1 | Client `lib/api/tests.ts`, MSW `tests-authoring`, route thư viện/trình soạn |
| U5 | U3 | Lượt làm tham chiếu `test_version`, `test_group`, `test_question`, `test_audio_asset`, `placement_setting`; dùng `TestScoring` |
| U6 | U4 | Dùng lại `features/tests/shared/QuestionRenderer` của trang xem trước |
| U7 | U2 | Cần tài khoản `SELF`, `GET /me/student-status` và nhánh học viên tiềm năng trong `RequireRole`/menu |
| U8 | U5, U6 | Dùng lại `AttemptService`, `GradingService`, trang làm bài và trang chấm, chỉ thêm nguồn `ASSIGNMENT` |

Không có cạnh U2 → U5: test đầu vào chỉ cần STUDENT `ACTIVE` (R-01), IT của U5 dùng học viên do giáo vụ tạo. Luồng e2e
"đăng ký → test" chạy ở cuối B3 khi U2 đã Done.

---

## Thứ tự giao (bolts)

| Bolt | Units (chạy song song được) | Điều kiện vào | Điều kiện xong (Definition of Done) |
|------|------------------------------|---------------|-------------------------------------|
| B1 | U1 | Plan, contracts, nfr.md, unit-of-work.md được duyệt | `./mvnw -B spotless:apply verify` xanh; FE lint/prettier/test/build xanh; `forgot-password` vượt ngưỡng (`app.ratelimit.*`) → 429 thật trên BE, FE hiện thông điệp; `AuthorizationMatrixIT` đã tái cấu trúc (xem mục Tệp dùng chung); review đạt |
| B2 | U2, U3, U4 | B1 Done | Mỗi unit xanh CI + review đạt; **nối API**: U4 tắt MSW cho `tests-authoring` và chạy với BE U3 thật (Playwright smoke: tạo bài 4 loại câu + âm thanh → xuất bản); quickstart bước 1–7 chạy được |
| B3 | U5, U6, U7 | B2 Done | Mỗi unit xanh CI + review đạt; **nối API**: U6 chạy với BE U5 thật; Playwright smoke "đăng ký → xác thực → làm test → kết quả → gửi tư vấn / tự ghi danh"; k6 `perf/placement-attempt.js` đạt PERF-01/02; quickstart bước 8–14, 16–18 |
| B4 | U8 | B3 Done | CI xanh + review; quickstart bước 15–17; `verify --all` cho feature (stage 3.6) |

Story P1 (US1–US3) vào B2 và B3, sớm nhất mà DAG cho phép: US1 và US2 xong ở B2, US3 xong ở B3. US4 (P2) ở B3 song song US3
vì chỉ phụ thuộc US1. US5 (P3) ở bolt cuối.

---

## Tệp dùng chung dễ xung đột khi chạy song song và quy ước

| Tệp / vùng | Unit chạm tới | Quy ước tránh xung đột |
|------------|---------------|------------------------|
| `backend/src/main/resources/db/migration/` | U2, U3, U5, U7, U8 | Dải số riêng cho mỗi unit, tiền tố `V20261119` (Flyway `out-of-order: true` đã bật, RE §4): **U1 `1200–1209`** (dự phòng, có thể không dùng) · **U2 `1210–1219`** (`V202611191210__identity_self_signup.sql`: CHECK `status`, `signup_source`, CHECK `auth_token.type`) · **U3 `1220–1229`** (bảng soạn bài, `test_audio_asset`, `placement_setting`) · **U5 `1230–1239`** (`test_attempt`, `test_answer`, `test_attempt_play`, `test_attempt_skill`, `placement_retake_override`; cột `assignment_id` nullable tạo sẵn ở đây) · **U7 `1240–1249`** (`package.open_for_self_enrollment`, `enrollment` nullable + `source` + CHECK + unique, `consultation_request`) · **U8 `1250–1259`** (`test_assignment`). Không sửa migration đã merge (const V). |
| `shared/web/ErrorCode.java`, `GlobalExceptionHandler` | mọi unit BE | **U1 thêm cả 19 mã** của contract một lần; unit sau chỉ dùng, không thêm (nếu thiếu thì sửa contract + 1 PR nhỏ riêng) |
| `application.yml`, `application-test.yml` | U1, U2, U5, U7 | **U1 thêm mọi khóa** ở quickstart.md §1 kèm mặc định; unit sau không sửa trừ khi đổi giá trị |
| `shared/security/SecurityConfig.java`, `identity/internal/ConsentGateFilter.java` | không unit nào | Endpoint public mới đều dưới `/api/v1/auth/` (SEC-11); diff hai tệp này phải rỗng. Nếu buộc phải sửa thì chỉ U1/U2 và cần leader review |
| `backend/src/test/java/com/englishplatform/security/AuthorizationMatrixIT.java` (653 dòng, `buildMatrix()` một khối) | U2, U3, U5, U7, U8 | **U1 tái cấu trúc**: thêm actor `PROSPECT`, `GRADER`; tách `buildMatrix()` thành các phương thức `rowsBase()` (001) + `rowsIdentity002()`, `rowsAuthoring002()`, `rowsAttempt002()`, `rowsCatalog002()`, `rowsAssignment002()` (rỗng); mỗi unit chỉ sửa phương thức của mình. Endpoint `/auth/*` mới test ở `SelfSignupSecurityIT` (U2) |
| `notification/internal/*NotificationListener.java` | U2 (Identity), U5 + U8 (Learning), U7 (Catalog) | Mỗi unit chỉ sửa listener của module phát event; U5 và U8 ở hai bolt khác nhau nên không đụng nhau. Template email là tệp riêng theo event |
| `notification/internal/DispatchService.java` | U1 | Chỉ U1 sửa (cờ `essential`) |
| Event record: `identity/*.java`, `catalog/CatalogEvents.java`, `learning/LearningEvents.java` | U2, U7, U5 + U8 | Event identity là tệp riêng; `CatalogEvents` chỉ U7; `LearningEvents` U5 rồi U8 (khác bolt) |
| `catalog/internal/AnonymizationListener.java` | U7 | Chỉ U7. Learning dùng listener mới `TestAnonymizationListener` (U5 tạo, U8 thêm hủy lần giao) |
| `catalog` code ở U2 (`GET /me/student-status`) | U2, U7 | U2 tạo `StudentStatusController` + truy vấn đọc trong `catalog/internal/enrollment`; U7 chỉ thêm trường `pendingSelfEnrollmentId` vào cùng DTO (khác bolt) |
| `frontend/src/app/router.tsx`, `AppLayout` (menu) | mọi unit FE | **U1 đăng ký sẵn mọi route mới** (lazy `page()` trỏ tới tệp trang placeholder của đúng thư mục unit) và mục menu; unit sau chỉ thay nội dung tệp trang. Chỉ U2 sửa `RequireRole.tsx` |
| `frontend/src/lib/api/types.ts`, `lib/api/{auth,catalog,tests}.ts` | mọi unit FE | **U1 viết type + hàm client cho toàn bộ contract 002**; unit sau chỉ sửa hàm thuộc phạm vi mình nếu lệch contract; khi BE merge thì chạy `npm run gen:api` trong PR "nối API" của bolt |
| `frontend/src/mocks/handlers/index.ts` | mọi unit FE | U1 tạo các tệp handler theo vùng và đăng ký sẵn: `auth-signup.ts` (U2), `tests-authoring.ts` (U4), `tests-taking.ts` (U6), `prospect.ts` (U7), `tests-assignment.ts` (U8); mỗi unit chỉ sửa tệp của mình |
| `frontend/src/lib/errorMessages` (thông điệp mã lỗi) | U1 | U1 thêm cả 19 thông điệp (UX-03) |
| `features/tests/shared/QuestionRenderer` | U4 (tạo), U6, U8 (dùng) | U4 sở hữu; U6/U8 cần đổi thì làm PR riêng nhỏ và U4 review |
| `frontend/package.json`, `package-lock.json` | U4 | Chỉ U4 thêm `@dnd-kit/*`; unit khác trong B2 không thêm phụ thuộc |
| Seed `demo-seed` | U3 (bài test, đặt công khai), U7 (gói mở bán) | Seed riêng theo module (`learning/internal/seed`, `catalog/internal/seed`), không sửa seed của module khác |

---

## Map story → unit

| Story | Unit |
|-------|------|
| S-US1.1–S-US1.8 | U2 (S-US1.5 hạ tầng ở U1) |
| S-US1.9 | U2 (lọc nguồn/trạng thái), U6 (kết quả test, làm lại sớm), U7 (tư vấn, ghi danh) |
| S-US2.1–S-US2.14 | U3 (BE) + U4 (FE) |
| S-US3.1–S-US3.10 | U5 (BE) + U6 (FE) |
| S-US4.1–S-US4.7 | U7 |
| S-US5.1 | U3 + U4 (quyền bài riêng nằm trong API soạn bài) |
| S-US5.2–S-US5.5 | U8 |
| S-X.1 | U1 (khung), U2, U3, U5, U6, U7, U8 (dòng matrix của mình) |
| S-X.2 | U2 (token), U5 (bài làm), U7 (tư vấn), U8 (lần giao) |

---

## Chi tiết từng unit

### U1 — Nền tảng chung & walking skeleton (B1 · M · #1)

**BE**
- `shared/storage`: `FileStorage`, `StoredFile`, `StorageProperties`, `LocalDiskFileStorage` (từ chối key có `..`, ghi tạm rồi đổi tên), `InMemoryFileStorage`; chọn bằng `app.providers.storage`; `FileStorageContractTest` cho cả hai adapter (PORT-01).
- `shared/ratelimit`: `RateLimiter`, `InMemoryRateLimiter` (cửa sổ trượt, trần 100.000 khóa, dọn định kỳ), `RateLimitProperties`; áp vào `POST /auth/forgot-password` (contract: sửa thêm rate limit). Unit test viết trước (SEC-05, SEC-12).
- `ErrorCode`: 19 mã mới; `GlobalExceptionHandler`: `RATE_LIMITED` → 429 + `Retry-After`, `MaxUploadSizeExceededException` → 413 `FILE_TOO_LARGE`.
- `DispatchService.notify(..., essential)` overload, test chứng minh vẫn chặn email ẩn danh (SEC-10).
- `application.yml`/`application-test.yml`: mọi khóa ở quickstart.md §1 + `spring.servlet.multipart.*`.
- `AuthorizationMatrixIT`: actor `PROSPECT`, `GRADER`, tách phương thức theo vùng (không đổi hành vi 001).

**FE**
- Route + placeholder + menu cho mọi màn của 002; client API + type cho toàn bộ contract; tệp MSW theo vùng; 19 thông điệp lỗi; `ForgotPasswordPage` hiện thông điệp 429.

**Không làm**: migration (dải 1200–1209 để dự phòng), nghiệp vụ.

### U2 — Tự đăng ký & xác thực email (B2 · M · #1)

- Migration `1210`. `UserStatus.PENDING_EMAIL_VERIFICATION`, `signup_source`, `AuthToken.Type.EMAIL_VERIFY`.
- `POST /auth/register` (SEC-04: luôn 202, 1 BCrypt mọi nhánh, bắt lỗi unique), `verify-email` (`markUsedIfUnused`), `resend-verification`; login 403 hai mã; nhánh `SELF` của `GuardianConsentService` (→ `ACTIVE` + `SelfSignupActivated`); `UserAdminService` 409 kèm `existingUserId`; `UserDirectory.search(..., source)`; `GET /me` thêm `signupSource`.
- Event + listener + template: `EmailVerificationRequested` (essential), `SignupAttemptOnExistingAccount` (dedupe theo giờ), `GuardianConsentPending` (mọi giáo vụ), `SelfSignupActivated`.
- `catalog`: `GET /me/student-status` (`prospect` = không có ghi danh nào có `activated_at`, `BE/catalog/internal/enrollment/Enrollment.java:64-65`; `pendingSelfEnrollmentId` trả null cho tới U7).
- FE: trang đăng ký/xác thực/chờ người giám hộ/gửi lại, `LoginPage` xử lý 403, `RequireRole` nhánh tiềm năng (menu hẹp theo FR-S05), `ProspectHome`, lọc nguồn ở trang người dùng.
- Test trước: `RegistrationIT`, `EmailVerificationIT`, `SelfSignupSecurityIT`, `AuthFlowIT` mở rộng, `GuardianConsentIT` nhánh `SELF`; Vitest cho Register/Verify.

### U3 — Ngân hàng đề, BE (B2 · M · #1)

- Migration `1220`. Entity `Test`, `TestVersion`, `TestGroup`, `TestQuestion`, `TestOption`, `AudioAsset`, `PlacementSetting`.
- `TestValidator` đủ danh sách lỗi FR-S12 (kể cả M-9), trả `issues[{path, code, message}]`; `TestAuthoringService` (nháp, sao chép sâu khi sửa bài đã xuất bản, xuất bản, gỡ xuất bản — chặn khi là test công khai M-8, nhân bản, xóa khi chưa xuất bản, phạm vi `LIBRARY`/`PRIVATE` M-15).
- `TestScoring` + `CefrBands` (TDD, REL-01) dùng cho `preview/score`; U5 dùng lại.
- `POST /test-media` (SEC-08) và `GET /test-media/{assetId}` (Range, SEC-09: ở U3 chỉ người soạn + giáo vụ; U5/U8 thêm nhánh người làm).
- `GET/PUT /placement/setting`. Seed bài test đầu vào 20 câu + mp3 ngắn.

### U4 — Trình soạn, FE (B2 · M · #1)

- Thư viện (lọc mục đích/trạng thái/phạm vi), trình soạn một trang: nhóm + câu, 5 nút thêm, sửa tại chỗ, `@dnd-kit` + nút lên/xuống, nhân bản câu, xóa có hoàn tác, tự lưu 1,5 s, tổng điểm theo kỹ năng, bảng ngưỡng CEFR, danh sách lỗi bấm để nhảy tới chỗ sai.
- `AudioUploader` (kiểm đuôi + dung lượng phía client trước khi gửi, nghe thử), `PreviewPage` dùng `QuestionRenderer`, cài đặt test đầu vào công khai.
- Làm trên MSW `tests-authoring.ts`; cuối B2 nối API U3 + Playwright smoke. Phiên thử SC-S03 (UX-01) ghi kết quả.

### U5 — Làm bài, chấm & test đầu vào, BE (B3 · L · #1)

- Migration `1230`. `AttemptService` (start idempotent, `AttemptView` không có đáp án, lưu câu upsert, `play`, `audio-issue`, submit chấm ngay, `submitIfExpired`), `AutoSubmitJob` (`deadline + 30 s`), `PlacementService` (`GET /placement`, 30 ngày từ `submitted_at`, override một lần), `GradingService` (`PUT /attempts/{id}/grader`, chấm câu, chuyển `COMPLETED`, mức tổng M-20), `GradingView` tối thiểu (PRIV-04).
- `ProficiencyService.profile` thêm `preliminary` (R-06). `TestAnonymizationListener`. Event `EssayGradingRequested`, `TestAttemptCompleted` + listener/template.
- Test trước: `TestScoringTest` (mở rộng), `AttemptClockIT`, `AutoSubmitJobIT`, `AnswerLeakIT`, `PlacementRetakeIT`, `GradingIT`, `AttemptConcurrencyIT`; k6 `perf/placement-attempt.js`.

### U6 — Làm bài & chấm, FE (B3 · M · #1)

- `PlacementPage` (chưa có bài → thông báo + nút tư vấn; ngày được làm lại), `AttemptPage` (đồng hồ theo offset `serverNow`, `useAnswerQueue` + `localStorage`, chỉ báo lưu, nút phát khóa khi hết lượt, cảnh báo vượt số từ M-21), `ResultPage` (CEFR theo kỹ năng, "Đang chờ chấm", "Chưa đánh giá", ghi chú sơ bộ), `GradingQueuePage`, `GradeAttemptPage` (hiện số từ, rubric), khối sơ bộ trong trang năng lực, nút "cho làm lại sớm" cho giáo vụ.
- Làm trên MSW `tests-taking.ts`; cuối B3 nối API U5; Playwright offline (REL-03) và viewport 360 px.

### U7 — Tư vấn & tự ghi danh (B3 · L · #1)

- Migration `1240`. `package.open_for_self_enrollment`; `enrollment.teacher_id` nullable + `source` + CHECK + unique một phần; `consultation_request`.
- `GET /offerings`, `/offerings/payment-instructions`, `POST /me/enrollments`, `POST /me/enrollments/{id}/cancel`, `PUT /enrollments/{id}/teacher` cho lần đầu (`Enrollment.changeTeacher` hiện NPE khi `teacherId == null`, RE §9.5), `activateOnFirstPayment` chặn khi chưa có giáo viên; tư vấn (tạo, của tôi, danh sách, cập nhật).
- Rà mọi chỗ dùng `teacherId()` (RE §9.5) và listener `TeacherReassigned`/`EnrollmentCreated` ở `scheduling`, `notification` (REL-08). Báo cáo công nợ thêm cột nguồn (R-07).
- FE: trang gói mở bán + xác nhận ghi danh + hướng dẫn thanh toán, thẻ ghi danh chờ có nút hủy, form tư vấn, trang quản lý tư vấn (hiện kết quả test qua `GET /students/{id}/proficiency`), cờ mở bán ở trang gói, lọc ghi danh `source`/`teacherMissing`.
- Test trước: `SelfEnrollmentIT` (song song, hủy, chặn thanh toán), `ConsultationIT`, `BillingFlowTest` ca chưa có giáo viên, `AnonymizationIT` phần tư vấn.

### U8 — Bài kiểm tra trong dạy học (B4 · M · #1)

- Migration `1250`. `TestAssignmentService` (giao: T chỉ học viên phụ trách → 404; A mọi học viên M-3; `REVEAL_NOT_ALLOWED` M-2; hủy khi chưa có lượt), `POST /test-assignments/{id}/attempts`, `late`, `score10`, reveal theo SEC-03, quyền chấm "người giao hoặc giáo vụ", `GET /me/test-assignments`, `progress.testResults`; event `TestAssigned`.
- FE: hộp thoại giao bài ở trang học viên của giáo viên/giáo vụ, trang "Bài kiểm tra được giao", điểm 0–10 trong trang tiến bộ; dùng lại `AttemptPage`, `ResultPage`, trang chấm.

---

## Kiểm tra hợp lệ

- **Không vòng**: cạnh cứng U1→{U2,U3,U4}, U3→U5, U4→U6, U2→U7, {U5,U6}→U8. Sắp xếp topo: U1, U2, U3, U4, U5, U6, U7, U8. Không unit nào có cạnh quay lại unit trước nó. Hai cạnh nét đứt (U3–U4, U5–U6) là phụ thuộc hợp đồng trong cùng bolt, không phải cạnh cứng.
- **Không phụ thuộc bolt sau**: U2, U3, U4 (B2) chỉ phụ thuộc U1 (B1); U5 (B3) ← U3 (B2); U6 (B3) ← U4 (B2); U7 (B3) ← U2 (B2); U8 (B4) ← U5, U6 (B3). Đạt.
- **Bao phủ user story**: US1 → U2 (+U1); US2 → U3, U4; US3 → U5, U6; US4 → U7; US5 → U8 (+ S-US5.1 ở U3, U4). Cả 47 story đều có trong ít nhất một unit (xem Map story → unit). Đạt.
- **Ranh giới module**: không unit nào tạo module mới; U2 chạm `catalog` một endpoint đọc nằm trong catalog (không làm identity gọi catalog); U7 gọi billing ← catalog theo hướng có sẵn (`EnrollmentApi`). `ModularityTests` là cổng của mọi unit.
- **Số unit**: 8 (trong khoảng 3–8).

## Tiêu chí hoàn thành mỗi unit

- Đáp ứng mọi cổng chất lượng của constitution: test trước cho logic trọng yếu (const IV), IT với PostgreSQL Testcontainers, `ModularityTests` xanh, phân quyền ở BE cho mọi endpoint mới (dòng matrix), migration mới không sửa migration cũ, không secret trong Git.
- NFR gắn với unit có bằng chứng kiểm chứng như cột "Cách kiểm chứng" ở nfr.md §2.
- PR < ~400 dòng thay đổi khi có thể (chia PR trong unit: migration + domain + test, rồi web + matrix, rồi FE); thay đổi security và schema dùng chung (`user_account`, `enrollment`) cần leader review (plan.md, Constitution Check).
- Review độc lập đạt (`verify`).

## Đề xuất sửa plan (không tự sửa)

1. Thay ví dụ tên migration "`V202611191200 … V202611191260__learning_tests.sql`" ở plan.md (Source Code) bằng dải số theo unit ở trên (nfr.md §4 P-9).
2. Thêm vào plan.md (Testing) việc tái cấu trúc `AuthorizationMatrixIT` thành phương thức theo vùng và actor `PROSPECT`, `GRADER` (nfr.md §4 P-8).
3. Ghi vào plan.md (Project Structure, FE) thư mục `features/tests/shared/` cho `QuestionRenderer` dùng chung giữa xem trước, làm bài và giao bài.
4. Các đề xuất P-1..P-10 của nfr.md §4 (đặc biệt P-1 rate limit theo email, P-2 unique lượt test đầu vào theo học viên, P-3 ngưỡng job tự nộp) nên được chốt **trước B2/B3** vì ảnh hưởng migration U3/U5 và service U2.

## Câu hỏi mở

1. Có giữ phương án tách BE/FE thành unit riêng để hai agent chạy song song, hay một agent làm tuần tự (khi đó gộp U3+U4, U5+U6, tổng thời gian dài hơn nhưng ít bước nối API)?
2. Có muốn đưa U7 lên B2 không? Chỉ được nếu bỏ phụ thuộc vào nhánh học viên tiềm năng của U2 (FE dùng MSW cho `student-status`), đổi lại B2 có 4 unit chạy song song và nhiều xung đột `catalog` hơn.
3. 002 có mốc demo không? Nếu có, cần gắn ngày cho bolt và quyết định cắt gì nếu thiếu thời gian (ứng viên: U8 là P3; NFR Should).

---

## Bổ sung 2026-11-25 (sau góp ý giảng viên; hạn báo cáo cuối 2026-12-10)

Ưu tiên đã duyệt: **P0** U12 (deploy, forward-headers), U10 (1 HV 1 GV + U2 F1), U11 (link phòng họp), U9 (nhãn câu hỏi) rồi U5/U6 có chẩn đoán · **P1** U7 · **P2** U8, Polish, 23 bug, feature 003.

| Unit | Tên | Mục tiêu | Module / thư mục | Story | NFR | Ước lượng | Migration |
|------|-----|----------|------------------|-------|-----|-----------|-----------|
| U9 | Nhãn câu hỏi & chủ đề | Người soạn gán mức, loại kiến thức, chủ đề; giáo vụ quản lý chủ đề; xuất bản bài test đầu vào bắt buộc đủ nhãn; nạp từ vựng CEFR-J; seed nhãn cho bài demo | BE `learning/internal/test/authoring`, mới `topic/`, `vocab/` · FE `features/tests/authoring`, `features/admin/tests/topics` | S-US2.15, S-US2.16 | REL-06, SEC-01, MAINT-02/03 | M (BE 2 + FE 2) | `V202611251010–1019` |
| U10 | Một học viên một giáo viên + sửa U2 F1 | Bất biến 1 GV, đổi giáo viên theo học viên; chặn kích hoạt lại tài khoản SELF chưa xác thực/chưa có đồng ý | BE `catalog/internal/enrollment`, `identity/internal/UserAdminService` · FE `features/catalog/enrollments`, `features/admin/students` | S-US4.8, S-US1.6 | REL-12, SEC-01, SEC-07 | S (BE 1,5 + FE 0,5) | `V202611251020–1029` |
| U11 | Link phòng họp | `teacher_profile.meeting_url`, adapter `external-link`, FE mở thẻ mới | BE `catalog` (hồ sơ GV, `TeacherDirectory`), `scheduling/internal/video`, `JoinService` · FE `features/classroom`, hồ sơ giáo viên | S-001.12 | SEC-15, PORT (const II) | S (BE 1 + FE 0,5) | `V202611251030–1039` |
| U12 | Vận hành thật | forward-headers, chính sách `/policy`, deploy VPS, k6 200 người dùng, phiên thử UX với thành viên nhóm | `deploy/`, `application.yml`, `frontend/src/features/legal` | — | SEC-13, SCAL-01, COST-01, UX-01/02 | M (2–3, gồm thời gian người dùng thuê VPS) | — |

**Thay đổi phạm vi unit cũ**:
- **U5** thêm: `Diagnosis` (hàm thuần, test trước), bảng `test_attempt_knowledge`, `test_attempt_topic`, `attempt_unknown_word`, cột `vocab_level` trong migration `1230`; endpoint đánh dấu từ; `diagnosis` trong kết quả và `preliminary`; ẩn danh hóa từ đã đánh dấu. Phụ thuộc thêm **U9**.
- **U6** thêm: `WordMarker` dùng chung (trang làm bài + trang kết quả), phần "Chẩn đoán" ở trang kết quả và hồ sơ năng lực. Phụ thuộc thêm **U9** (FE).
- **U7** sửa: tự ghi danh nhận giáo viên hiện tại; phân công theo học viên. Phụ thuộc thêm **U10**.

**DAG bổ sung**: U3 → U9 → U5; U4 → U9 (FE) → U6; U10 → U7; U11, U12 không phụ thuộc unit 002 nào (U12 deploy sau khi P0 code merge).

| Bolt | Units | Điều kiện xong |
|------|-------|----------------|
| B3a | U9, U10, U11, U12 (phần cấu hình + chính sách) | CI xanh + review; matrix đủ dòng mới |
| B3b | U5, U6 (có chẩn đoán) · U12 deploy lần 1 | Playwright "đăng ký → test → chẩn đoán" trên bản deploy; k6 200 VU |
| B4 | U7 | như B3 cũ |
| B5 | U8, Polish (T207–T213), bug, feature 003 (spec riêng) | `verify --all` |
