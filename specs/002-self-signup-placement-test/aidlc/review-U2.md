# Review độc lập — U2 (Tự đăng ký & xác thực email) — 002-self-signup-placement-test

- **Ngày**: 2026-11-20 · **Reviewer**: agent review độc lập (read-only, không chạy build)
- **Phạm vi**: commit `51edfb7` (T031–T065) trên nhánh `feat/002-self-signup-placement-test`
- **Đối chiếu**: constitution 1.0.1; stories.md S-US1.1–S-US1.9, S-X.2 (phần token); nfr.md (SEC-01/04/05/06/07/10/11,
  PRIV-01/03/06, PERF-05/06, REL-08, UX-02/03/04, MAINT-02/03); unit-of-work.md §U2 và bảng tệp dùng chung;
  contracts/rest-api.md; data-model.md; ghi chú F2, F4 của build-test-U1.md.
- Giới hạn: reviewer không có shell nên không chạy `git diff`/build/test; kết luận dựa trên đọc mã ở trạng thái hiện tại
  của nhánh. Kết quả build/test xem build-test-U2.md (agent khác viết).

## Review

### Constitution

| Nguyên tắc | Kết quả | Bằng chứng |
|---|---|---|
| I. Modular Monolith | Đạt | `catalog/internal/web/StudentStatusController.java:15-34` tính `prospect` trong catalog (identity không gọi catalog); notification đọc người nhận qua `UserDirectory` (`IdentityNotificationListener.java:92`); event là record public ở package gốc `identity/*.java` |
| II. Ports & Adapters | Đạt / N/A | Gửi email qua `DispatchService` + port `EmailSender` có sẵn; không thêm SDK |
| III. Free-First & YAGNI | Đạt | Rate limit dùng `InMemoryRateLimiter` của U1; không thêm hạ tầng hay thư viện FE |
| IV. Test trọng yếu | Đạt | IT Testcontainers: `RegistrationIT`, `EmailVerificationIT`, `GuardianConsentIT`, `SelfSignupSecurityIT`, `UserSourceFilterIT`, `StudentStatusIT`, `LogPrivacyIT`; unit `IdentityNotificationListenerTest`, `EssentialFlagUsageTest`; matrix `AuthorizationMatrixIT.java:208-223`. Không kiểm được thứ tự "test trước" vì U2 là một commit (MAINT-02) |
| V. Bảo mật & dữ liệu cá nhân | Đạt, có ghi chú | Phân quyền BE: `StudentStatusController.java:28` `hasRole('STUDENT')`; BCrypt mọi nhánh `RegistrationService.java:90`; token chỉ lưu SHA-256 `EmailVerificationService.java:60-64`; migration mới, không sửa migration cũ. Ghi chú: F1 (đường kích hoạt lại bỏ qua đồng ý người giám hộ), F3 (token thô nằm trong `notification_dispatch.body_html`/`event_publication`) |

### Kiểm tra cụ thể theo yêu cầu

- **Migration** `V202611191210__identity_self_signup.sql` nằm đúng dải U2 (1210–1219); chỉ ALTER/CREATE INDEX, không sửa
  migration cũ. Tên ràng buộc `user_account_status_check`, `auth_token_type_check` khớp tên Postgres tự sinh của
  `V2__identity.sql:13-14,31`; `VARCHAR(30)` đủ cho `PENDING_EMAIL_VERIFICATION` (26 ký tự). Đạt MAINT-03.
- **AuthorizationMatrixIT**: phần U2 nằm gọn trong `rowsIdentity002()` (`AuthorizationMatrixIT.java:208-223`): `GET
  /me/student-status` (S, OS, P → 200; A, T, OT, G → 403), `GET /users?source=SELF&status=PENDING_EMAIL_VERIFICATION` (A →
  200, còn lại 403). Không thấy dấu vết sửa phương thức của unit khác (không chạy được `git diff` để khẳng định tuyệt đối).
- **SecurityConfig.java** (+2 dòng): `SecurityConfig.java:170-171` chỉ thêm `setExposedHeaders(List.of("Retry-After"))`
  vào CORS — đúng đề xuất F2 của review U1, không thêm `permitAll` (danh sách miễn kiểm vẫn là `:66-73`), không đụng
  `ConsentGateFilter`. Đúng tinh thần SEC-11 (0 đường public mới) nhưng trái chữ quy ước "diff phải rỗng" ở
  unit-of-work.md:92; quy ước cho phép U2 sửa khi có leader review → xem F2.
- **Chống dò tài khoản (SEC-04)**: `/register` luôn 202 thân rỗng (`AuthController.java:130-143`); thứ tự rate limit →
  validate (không phụ thuộc dữ liệu DB) → đúng 1 BCrypt → ghi theo nhánh (`RegistrationService.java:82-99`); vi phạm
  unique do song song được nuốt và trả như thường (`:93-98`); nhánh email đã có chỉ phát event (`:130`).
  `/resend-verification` luôn 202, rate limit trước khi tra DB (`EmailVerificationService.java:106-118`). Login chỉ trả
  403 `EMAIL_NOT_VERIFIED`/`GUARDIAN_CONSENT_PENDING` **sau** khi mật khẩu đúng (`AuthService.java:92-105`). IT đo chênh
  trung vị có dung sai (`RegistrationIT.java:~310-329`). Đạt.
- **Token (SEC-06)**: 256 bit, SHA-256, TTL `app.auth.email-verify-ttl` mặc định 24h (`EmailVerificationService.java:44,
  60-64`); cấp mới thu hồi cũ (`:59`); dùng một lần bằng `markUsedIfUnused` + khóa hàng người dùng (`:85-92`); hết
  hạn/đã dùng/sai → 410. Ẩn danh hóa thu hồi mọi loại token kể cả `EMAIL_VERIFY` (`AnonymizationService.java:71-73`). Đạt
  ở bảng `auth_token`; xem F3 cho các bảng khác.
- **Rate limit (SEC-05, SEC-07)**: `register-ip`, `register-email` trước mọi truy vấn/BCrypt (`RegistrationService.java:
  85-87`); `resend-interval` + `resend-email` (`EmailVerificationService.java:111-113`); login `login-ip` trước truy
  vấn, `login-failed-email` chặn cả lần nhập đúng (`AuthService.java:79-97`); 429 có `Retry-After` qua handler của U1.
  Đạt.
- **Không log email/token (PRIV-03)**: không có câu lệnh log mới trong `identity`/`notification`; `LogPrivacyIT.java:
  100-133` khẳng định log không chứa mật khẩu, token thô, `verify-email?token=`. Đạt (chưa có khẳng định "không chứa
  email", nhưng không có lệnh log nào nhận email).
- **Dưới 16 tuổi chờ người giám hộ**: xác thực → `AWAITING_GUARDIAN_CONSENT` + `GuardianConsentPending`
  (`EmailVerificationService.java:93-97`); login 403 trước khi cấp token (`AuthService.java:102-105`); email thường vẫn
  bị chặn, chỉ `verify-email` dùng `essential=true` (`IdentityNotificationListener.java:90-106`); ghi đồng ý → `ACTIVE`
  + `SelfSignupActivated(true)`, không gửi lời mời (`GuardianConsentService.java:101-106`). Đạt ở luồng chính; có lỗ hổng
  qua đường ngừng/kích hoạt lại → F1.
- **Ghi chú U1 giao cho U2**: **F2 đã xử lý** — `SecurityConfig.java:171` expose `Retry-After`; test FE theo nhánh body
  `retryAfterSeconds` ở `RegisterPage.test.tsx:108` và `signupErrors.ts:7`. **F4 đã xử lý** —
  `EssentialFlagUsageTest.java:47-48` khẳng định `containsExactly("IdentityNotificationListener.java \"verify-email\"")`
  (đúng 1 lời gọi, đúng template).

### Đối chiếu acceptance criteria

| AC | Kết quả | Bằng chứng |
|---|---|---|
| S-US1.1 #1 tạo SELF/`PENDING_EMAIL_VERIFICATION`, gửi email, chưa đăng nhập được | Đạt | `UserAccount.java:79-93`; `RegistrationService.java:101-115`; `AuthService.java:99-101` |
| S-US1.1 #2 SĐT không bắt buộc | Đạt | `AuthController.java:102-106` (`^$|...`); `RegisterPage.tsx:31-37,77` |
| S-US1.1 #3 bắt buộc tích đồng ý | Đạt | `RegisterPage.tsx:38,163`; BE `acceptedPolicyVersion` `@NotBlank` + so phiên bản `RegistrationService.java:141-145` |
| S-US1.1 #4 bản ghi đồng ý + mật khẩu băm | Đạt | `RegistrationService.java:113,134-138` (cùng `TransactionTemplate`); `:90` |
| S-US1.1 #5 chính sách mật khẩu | Đạt | `RegistrationService.java:146`; `RegisterPage.tsx:30` (`passwordSchema`) |
| S-US1.1 #6 luồng mời 001 giữ nguyên | Đạt | `UserAdminService.java:91-106`; `GuardianConsentService.java:107-108` |
| S-US1.2 #1 ≥16 tuổi → ACTIVE, đăng nhập được | Đạt | `EmailVerificationService.java:93-98`; `UserAccount.java:106-109` |
| S-US1.2 #2–#4 link đã dùng/hết hạn/bị thay → báo + gửi lại | Đạt | `EmailVerificationService.java:80-92`; `VerifyEmailPage.tsx:50-62` (xem F9) |
| S-US1.2 #5 chưa xác thực không đăng nhập được | Đạt | `AuthService.java:99-101` |
| S-US1.2 #6 <16 tuổi → chờ người giám hộ | Đạt | `EmailVerificationService.java:93-97`; `VerifyEmailPage.tsx:24-26` |
| S-US1.3 #1 gửi lại, link cũ mất hiệu lực | Đạt | `EmailVerificationService.java:57-68,114-117` |
| S-US1.3 #2 đăng ký lại email đang chờ → không trùng, link mới | Đạt | `RegistrationService.java:118-127` |
| S-US1.3 #3 gửi lại với email không tồn tại/đã xác thực → như nhau | Đạt | `AuthController.java:152-156` luôn 202 |
| S-US1.4 #1 email đã có → không tạo, thông báo chung kèm gợi ý đăng nhập/quên mật khẩu | Đạt một phần | BE đạt (`RegistrationService.java:129-130`, email `signup-attempt-existing.html:11-12`); màn hình sau đăng ký chỉ có link đăng nhập, thiếu "quên mật khẩu" (`RegisterSentPage.tsx:70-74`) → F6 |
| S-US1.4 #2 phản hồi giống nhau | Đạt | `AuthController.java:129-143` |
| S-US1.4 #3 lỗi định dạng được báo cụ thể | Đạt | `@Valid` `AuthController.java:97-108` |
| S-US1.4 #4 song song cùng email → 1 tài khoản | Đạt | `RegistrationService.java:91-98`; `RegistrationIT.java:~230-245` |
| S-US1.5 #1–#4 rate limit đăng ký/gửi lại, không lộ email, hết cửa sổ thì chạy lại | Đạt | `RegistrationService.java:85-87`; `EmailVerificationService.java:111-113` (khóa theo email chuẩn hóa, trước DB) |
| S-US1.6 #1 tạo + gửi email + chờ người giám hộ sau xác thực | Đạt | `IdentityNotificationListener.java:90-106` (`essential=true`); `EmailVerificationService.java:93-97` |
| S-US1.6 #2 đăng nhập chỉ thấy hướng dẫn | Đạt | `AuthService.java:102-105`; `LoginPage.tsx:47-50` → `/guardian-pending` |
| S-US1.6 #3 mọi API khác bị từ chối | Đạt ở luồng chính | không cấp token (`AuthService.java:102-108`); `ConsentGateFilter.java:59-60` chỉ cho `ACTIVE`. Lỗ hổng qua kích hoạt lại → F1 |
| S-US1.6 #4 giáo vụ nhận thông báo, có trong danh sách chờ | Đạt | `IdentityNotificationListener.java:124-145`; `GuardianConsentIT.java:167-168` (Awaitility ≤ 5 s, PERF-05) |
| S-US1.7 #1 danh sách chờ có họ tên, email, ngày sinh, **ngày đăng ký** | Đạt một phần | thiếu ngày đăng ký: `UserAdminController.java:43-53` không có `createdAt`, `UsersPage.tsx:161-168` → F5 |
| S-US1.7 #2 ghi đồng ý → ACTIVE + email "đã sẵn sàng" | Đạt | `GuardianConsentService.java:101-106`; `IdentityNotificationListener.java:147-164`; `self-signup-ready.html` |
| S-US1.7 #3 không gửi lời mời | Đạt | `GuardianConsentService.java:105` (return trước `issueInvite`) |
| S-US1.7 #4 thiếu trường → từ chối | Đạt (giữ 001) | `GuardianConsentIT.java:289-292` |
| S-US1.8 #1 trang chào với các lối vào | Đạt một phần | `ProspectHome.tsx:5-21` có 3 lối vào theo T064; "kết quả test", "hồ sơ", "quyền dữ liệu" đi qua menu/U6 → F11 |
| S-US1.8 #2 chặn đặt lịch/chức năng học viên đang học | Đạt | FE `RequireRole.tsx:21-37,67-69`; BE chặn như 001 (`StudentStatusIT`, T037) |
| S-US1.8 #3 không xem dữ liệu người khác | Đạt | matrix actor `P` mirror từ `OS` (`AuthorizationMatrixIT.java:191-196`) |
| S-US1.8 #4 có ghi danh kích hoạt → giao diện 001 | Đạt | `StudentStatusController.java:32-33` (`existsByStudentIdAndActivatedAtIsNotNull`) |
| S-US1.9 #1 lọc theo nguồn | Đạt | `UserAccountRepository.java:39-52`; `UsersPage.tsx:50-51` |
| S-US1.9 #2 lọc theo trạng thái | Đạt (phần U2) | `PENDING_EMAIL_VERIFICATION`, `AWAITING_GUARDIAN_CONSENT` lọc được (`UsersPage.tsx:36-38,132`); "Tiềm năng/Đang học" là trạng thái suy ra, chưa lọc được → F11 |
| S-US1.9 #4 tạo trùng email → báo + mở hồ sơ hiện có | Đạt | `UserAdminService.java:83-90`; `CreateUserDialog.tsx:57-61,168-176` (xem F8) |
| S-X.2 #4 ẩn danh hóa thu hồi token xác thực email | Đạt (mã), thiếu test | `AnonymizationService.java:71-73`; không IT nào kiểm `EMAIL_VERIFY` sau ẩn danh hóa → F4 |

### NFR

| NFR | Kết quả | Ghi chú |
|---|---|---|
| SEC-01 | Đạt | matrix `rowsIdentity002`; endpoint `/auth/*` mới ở `SelfSignupSecurityIT` |
| SEC-04 | Đạt | xem trên |
| SEC-05 | Đạt | xem trên; resend không có bucket theo IP (F10) |
| SEC-06 | Đạt ở `auth_token`; xem F3 | |
| SEC-07 | Đạt ở login/refresh/filter; xem F1 (đường admin) | |
| SEC-10 | Đạt | `EssentialFlagUsageTest.java:47-48` |
| SEC-11 | Đạt về bề mặt public; diff `SecurityConfig` khác rỗng → F2 | |
| PRIV-01 | Đạt | `RegistrationService.java:92,113,124,134-138` |
| PRIV-03 | Đạt | `LogPrivacyIT.java:100-133` |
| PRIV-06 | Đạt | không thêm xóa cứng; `deleteByStudentId` duy nhất là của 001 (`AnonymizationService.java:70`) |
| PERF-05 | Đạt | `GuardianConsentIT.java:167-168` |
| PERF-06 | Đạt một phần | email tới `FakeEmailSender` ≤ 10 s (`LogPrivacyIT.java:36-45,114`); phần đo tay SMTP không kiểm được trong mã |
| REL-08 | Đạt | dedupe `user:{id}:verify:{tokenId}`, `signup-existing:{yyyyMMddHH}`, `guardian-pending:{studentId}` (`IdentityNotificationListener.java:98,115,132`) |
| UX-02, UX-03 | Đạt | form 4 trường bắt buộc + SĐT + 1 ô đồng ý, lỗi tại từng ô; template tiếng Việt |
| UX-04 | Không kiểm được | không thấy Playwright 360 px trong commit → F12 |
| MAINT-02 | Không kiểm được thứ tự | một commit chung → F12 |
| MAINT-03 | Đạt | dải 1210 |

## Findings

| # | Mức | Nguyên tắc / AC / NFR | Mô tả | Bằng chứng | Đề xuất sửa |
|---|---|---|---|---|---|
| F1 | NON-BLOCKING (major — nên sửa trước khi merge vào `main`) | Const V (dữ liệu trẻ em), FR-030, S-US1.6 #3, SEC-07, data-model.md:24 | Tài khoản `SELF` đã có `password_hash` ngay lúc đăng ký. `changeStatus(INACTIVE)` nhận mọi trạng thái nguồn, và `reactivatedStatus` trả `ACTIVE` chỉ vì `passwordHash != null`. Giáo vụ gọi API ngừng rồi kích hoạt lại một tài khoản `AWAITING_GUARDIAN_CONSENT` (dưới 16 tuổi) hoặc `PENDING_EMAIL_VERIFICATION` sẽ làm nó thành `ACTIVE`: bỏ qua đồng ý người giám hộ và xác thực email, đăng nhập được, `ConsentGateFilter` cho qua. Với 001 không xảy ra vì tài khoản `ADMIN` chưa có mật khẩu trước khi đồng ý/nhận lời mời → đây là hồi quy do U2. data-model.md chỉ cho `ACTIVE <──> INACTIVE`. Giao diện hiện không có nút cho trường hợp này (`UsersPage.tsx:270`), nhưng BE mới là lớp bảo vệ | `UserAdminService.java:121-138` (INACTIVE từ mọi trạng thái), `:158-165` (`passwordHash != null` → `ACTIVE`); `ConsentGateFilter.java:59-60` | Trong `reactivatedStatus` kiểm `invitations.missingGuardianConsent(user)` **trước** `passwordHash` (→ `AWAITING_GUARDIAN_CONSENT`); và từ chối `INACTIVE` khi tài khoản đang `PENDING_EMAIL_VERIFICATION` (`INVALID_STATE_TRANSITION`) hoặc nhớ trạng thái trước khi ngừng. Thêm IT: SELF dưới 16 tuổi chờ đồng ý → INACTIVE → ACTIVE vẫn không đăng nhập được |
| F2 | NON-BLOCKING (minor, quy trình) | unit-of-work.md:92, SEC-11, constitution "Quy trình" (security cần leader review) | `SecurityConfig.java` bị sửa (+2 dòng) trong khi quy ước yêu cầu diff rỗng; quy ước cho phép U2 sửa nếu có leader review. Thay đổi hợp lý (đóng F2 của U1), không thêm `permitAll`, chỉ mở header `Retry-After` cho origin FE đã cấu hình | `SecurityConfig.java:170-171`; danh sách public không đổi `:64-73` | Ghi rõ trong PR/build-test-U2 rằng đây là ngoại lệ có chủ đích (lý do: U1 F2) và lấy leader review; cập nhật câu SEC-11 ở nfr.md:137 ("diff rỗng, trừ CORS `exposedHeaders`") để khỏi lệch tài liệu |
| F3 | NON-BLOCKING (minor) | SEC-06 ("0 token thô trong DB"), PRIV-03 | Token thô vẫn được lưu bền ở hai nơi: (a) `event_publication` của Spring Modulith lưu `EmailVerificationRequested` đã serialize gồm `rawToken`, `email`, `fullName`; (b) `notification_dispatch.body_html` chứa email đã render có link `?token=`. IT chỉ kiểm bảng `auth_token`. Cùng mẫu với `UserInvited`/`PasswordResetRequested` của 001 nên là rủi ro kế thừa. Ngoài ra `email`, `fullName` trong event không được listener dùng (listener đọc lại qua `UserDirectory`) | `identity/EmailVerificationRequested.java:9-10`; `IdentityNotificationListener.java:92-103`; `DispatchService.java:98-100`; `EmailVerificationIT.java:205` | Tối thiểu: ghi rủi ro vào nfr.md (bảng rủi ro) và thu hẹp câu SEC-06 thành "bảng `auth_token`". Tốt hơn: bỏ `email`, `fullName` khỏi event (sửa test đang lọc theo `e.email()` ở `RegistrationIT.java:97`, `LogPrivacyIT.java:124` sang `userId`); xóa/ghi đè `body_html` sau khi `SENT` cho template chứa token; dọn `event_publication` đã hoàn thành theo lịch |
| F4 | NON-BLOCKING (minor) | S-X.2 #4, MAINT-02 | Mã đã thu hồi mọi loại token khi ẩn danh hóa (kể cả `EMAIL_VERIFY`), và `verify` còn đòi trạng thái `PENDING_EMAIL_VERIFICATION`, nhưng không có test nào khẳng định AC này | `AnonymizationService.java:71-73`; chỉ `EmailVerificationIT.java` nhắc `EMAIL_VERIFY` | Thêm IT: đăng ký → ẩn danh hóa → `verify-email` bằng token cũ → 410 và `auth_token.used_at` khác null |
| F5 | NON-BLOCKING (minor) | S-US1.7 #1 | Danh sách chờ thiếu "ngày đăng ký" | `UserAdminController.java:43-53` (không có `createdAt`); `UsersPage.tsx:161-168` | Thêm `createdAt` vào `UserDto` (và type FE), hiện cột "Ngày tạo" hoặc hiện khi lọc `AWAITING_GUARDIAN_CONSENT` |
| F6 | NON-BLOCKING (minor) | S-US1.4 #1 | Màn hình sau đăng ký chỉ có link đăng nhập, không gợi ý "quên mật khẩu" như AC (email cho chủ tài khoản thì có cả hai) | `RegisterSentPage.tsx:70-74` | Thêm link `/forgot-password` cạnh "Quay lại đăng nhập" (giống nhau cho mọi nhánh nên không lộ thông tin) |
| F7 | NON-BLOCKING (minor) | SEC-04/lạm dụng kênh email | Email xác thực chèn `fullName` do người đăng ký tự nhập (tối đa 150 ký tự) và gửi tới địa chỉ bất kỳ → có thể bị dùng để gửi chuỗi văn bản tùy ý (spam/lừa đảo) từ tên miền trung tâm. Đã escape HTML và có rate limit nên rủi ro thấp | `verify-email.html:8`; `IdentityNotificationListener.java:103`; `AuthController.java:98` | Bỏ tên trong email xác thực ("Xin chào,") hoặc rút ngắn và lọc ký tự URL trong `fullName` |
| F8 | NON-BLOCKING (minor) | S-US1.9 #4 | 409 `EMAIL_TAKEN` trả `existingUserId` cho mọi vai trò, FE luôn dẫn tới `/admin/students/{id}`; nếu email thuộc giáo viên/giáo vụ thì link sai trang | `UserAdminService.java:84-90`; `CreateUserDialog.tsx:168-176` | Trả thêm `existingRole` trong detail (hoặc chỉ trả `existingUserId` khi là STUDENT) và chọn link theo vai trò |
| F9 | NON-BLOCKING (minor) | S-US1.2 #2–#3, UX-03 | Trang xác thực coi mọi lỗi (mạng, 5xx) là "link hết hạn hoặc đã dùng" | `VerifyEmailPage.tsx:50-62` | Chỉ hiện thông điệp đó khi `ApiError.code === 'TOKEN_INVALID'`; lỗi khác hiện thông điệp chung + nút thử lại |
| F10 | NON-BLOCKING (info) | SEC-05, T045 | T045 ghi `resend(email, ip)` nhưng bản cài chỉ giới hạn theo email; một IP gửi được cho nhiều tài khoản đang chờ (mỗi tài khoản ≤ 3 lần/giờ). Vẫn đúng chữ SEC-05 | `EmailVerificationService.java:106-113`; `AuthController.java:152-156` | Tùy chọn: thêm bucket `resend-ip` (dùng lại `register-per-ip-hour`) hoặc sửa T045 cho khớp |
| F11 | NON-BLOCKING (info) | S-US1.8 #1, S-US1.9 #2 | Trang chào có 3 lối vào (đúng T064), chưa có "kết quả test của mình", "hồ sơ", "quyền dữ liệu" trên trang; bộ lọc "Tiềm năng/Đang học" chưa có vì là trạng thái suy ra từ catalog | `ProspectHome.tsx:5-21`; `UsersPage.tsx:36-51` | Ghi rõ phần còn lại cho U6/U7 (hoặc thêm link "Hồ sơ" và "Kết quả test" trên trang chào khi U6 xong) |
| F12 | NON-BLOCKING (info) | UX-04, MAINT-02, PERF-06 | Không có bằng chứng trong mã cho Playwright 360 px, đo tay SMTP; không xác định được test viết trước code vì U2 là một commit | — | Ghi kết quả đo/viewport vào build-test-U2.md hoặc checkpoint B2 |

Tổng: 0 BLOCKING, 12 NON-BLOCKING (1 major: F1).

**Verdict đề xuất: PASS_WITH_NOTES** — Mọi AC chính của S-US1.1–S-US1.9 (phần U2) và các NFR bảo mật then chốt
(chống dò email, token một lần, rate limit, không log bí mật, chặn người dưới 16 tuổi ở luồng chính) đều có mã và test,
F2/F4 của U1 đã xử lý; nên sửa F1 (đường ngừng/kích hoạt lại bỏ qua đồng ý người giám hộ) trước khi merge vào `main`.
