# Build & Test Report — U1 — 002-self-signup-placement-test

- **Ngày (UTC)**: 2026-11-19 (chạy lúc ~17:37–17:42 UTC)
- **Unit**: U1 (bolt B1) — nhánh `feat/002-self-signup-placement-test`, commit `7889fb2` (BE), `f18820f` (FE)
- **Tasks trong phạm vi**: T001–T030 — hoàn thành: 30/30 (đều đánh `[x]` trong tasks.md)

## 1. Build

| Thành phần | Lệnh | Kết quả | Ghi chú |
|------------|------|---------|---------|
| Backend (format + build + test) | `export JAVA_HOME="/c/Program Files/Java/jdk-21.0.12"; export PATH="$PATH:.../DockerDesktop/resources/bin"; cd backend && ./mvnw -B spotless:check verify` | PASS — `BUILD SUCCESS`, exit 0, 04:40 min | Spotless: "269 files clean - 0 needs changes" (269 tệp lấy từ cache, không định dạng lại). Enforcer RequireJavaVersion passed. Dùng `spotless:check` thay cho `spotless:apply` ở checkpoint — chặt hơn, không sửa tệp. |
| Frontend lint | `cd frontend && npm run lint` (oxlint src) | PASS — exit 0 | 17 cảnh báo, 0 lỗi (`only-export-components`, `purity`, `set-state-in-effect`); `router.tsx:78` là tệp U1 có chạm, các cảnh báo còn lại ở tệp của 001. |
| Frontend format | `npx prettier --check src` | PASS — exit 0 | "All matched files use Prettier code style!" |
| Frontend build | `npm run build` | PASS — exit 0, built in 1.99s | Cảnh báo chunk > 500 kB (`ClassroomPage` 648.96 kB) — có từ trước, không thuộc U1. |

## 2. Test

| Bộ test | Lệnh | Pass / Fail / Skip | Ghi chú |
|---------|------|--------------------|---------|
| BE unit test (surefire) | trong `./mvnw -B spotless:check verify` | 164 / 0 / 0 | Errors: 0 |
| BE integration test (failsafe, Testcontainers PostgreSQL) | như trên | 190 / 0 / 0 | Errors: 0; Docker chạy được |
| FE vitest (toàn bộ) | `npm run test -- --run` | 141 / 0 / 0 (24 tệp) | |
| FE 2 tệp U1, verbose | `npx vitest --run --reporter=verbose src/components/useApiErrorToast.test.ts src/features/auth/ForgotPasswordPage.test.tsx` | 23 / 0 / 0 | chạy thêm để xác nhận từng test |

Test mới/sửa của U1 (số test quan sát trong log):

| Test | Loại | Kết quả |
|------|------|---------|
| `shared.ratelimit.InMemoryRateLimiterTest` | unit | 11 pass |
| `shared.storage.FileStorageContractTest` (abstract) qua `LocalDiskFileStorageTest` | unit | 14 pass |
| `shared.storage.FileStorageContractTest` qua `InMemoryFileStorageTest` | unit | 5 pass |
| `shared.web.GlobalExceptionHandlerTest` | unit | 23 pass |
| `notification.internal.NotificationDispatchTest` | unit | 6 pass |
| `notification.internal.EssentialFlagUsageTest` | unit | 1 pass |
| `architecture.FileSystemImportTest` | unit | 1 pass |
| `ModularityTests` (đã có, chạy lại) | unit | 2 pass |
| `identity.ForgotPasswordRateLimitIT` | IT | 3 pass |
| `security.AuthorizationMatrixIT` (tái cấu trúc) | IT | 7 pass |
| FE `useApiErrorToast.test.ts` | vitest | 21 pass (đủ 19 mã + 2 test chung) |
| FE `ForgotPasswordPage.test.tsx` | vitest | 2 pass (429 RATE_LIMITED hiện thông điệp tiếng Việt kèm số phút, nút gửi dùng lại được; 202 như cũ) |

IT chập chờn `scheduling.SchedulingNotificationIT` (gồm `anonymizationDeletesStudentNotificationsAndMasksRecipient`): 5 / 0 / 0 ngay lần đầu — không cần chạy lại.

## 3. Review độc lập (theo constitution)

| Nguyên tắc | Kết quả (Đạt / Vi phạm / N/A) | Bằng chứng (file:dòng) |
|------------|-------------------------------|------------------------|
| I. Modular Monolith | Đạt | `ModularityTests` 2 pass; rate limiter và storage nằm ở `shared/` (`backend/src/main/java/com/englishplatform/shared/ratelimit/`, `shared/storage/`); `FileSystemImportTest` pass |
| II. Provider-Agnostic | Đạt | Port `shared/storage/FileStorage.java`; adapter chọn qua cấu hình: `LocalDiskFileStorage.java:21` (`app.providers.storage=local`, matchIfMissing), `InMemoryFileStorage.java:17` (`fake`) |
| III. Free-First & YAGNI | Đạt | Rate limit trong bộ nhớ (`InMemoryRateLimiter.java:31,69` — `maxKeys`, `synchronized`), không thêm Redis/broker |
| IV. Kiểm thử trọng yếu | Đạt | IT dùng Testcontainers PostgreSQL (190 IT pass); rate limit có unit + IT; phân quyền `AuthorizationMatrixIT` pass |
| V. Bảo mật & Dữ liệu cá nhân | Đạt | Rate limit trước service: `identity/internal/web/AuthController.java:121-125`; `essential` chỉ bỏ điều kiện chờ đồng ý, giữ chặn email ẩn danh: `notification/internal/DispatchService.java:90-91`; chặn path traversal: `shared/storage/LocalDiskFileStorage.java:32-33`; U1 không thêm migration |

## 4. Phát hiện

| # | Mức độ | Mô tả | File | Đề xuất |
|---|--------|-------|------|---------|
| 1 | Thấp | oxlint báo `only-export-components` ở tệp U1 có chạm (cảnh báo, không chặn build) | `frontend/src/app/router.tsx:78` | Có thể bỏ qua hoặc tách export không phải component |
| 2 | Thông tin | Cảnh báo chunk > 500 kB khi build (có từ 001) | `ClassroomPage` bundle | Không thuộc U1 |
| 3 | Thông tin | Không tự gọi thật `POST /api/v1/auth/forgot-password` trên ứng dụng chạy local; tiêu chí "forgot-password 429 thật" được xác nhận qua `ForgotPasswordRateLimitIT` (Testcontainers, 3 pass) | — | Thử thủ công theo quickstart nếu cần demo |

## 5. Verdict

**PASS_WITH_NOTES** — Checkpoint U1/B1 đạt: BE `spotless:check verify` xanh (164 unit + 190 IT, 0 fail/skip), FE lint/prettier/test (141)/build xanh; mọi test mới của U1 có chạy và pass; chỉ còn cảnh báo lint/bundle không chặn.

---

## Review (reviewer độc lập, 2026-11-20, read-only)

Phạm vi: mã của commit `7889fb2` (BE) và `f18820f` (FE), đối chiếu constitution 1.0.1, T001–T030, nfr.md (SEC-05/08/10/11/12, PORT-01/02, UX-03, PERF-08, MAINT-01..04, COST-01), unit-of-work.md §U1. Reviewer không chạy lại build; kết quả build/test lấy theo mục 1–2 ở trên.

**Constitution**
- I (Modular Monolith): Đạt. Rate limiter/storage ở `shared/`; `AuthController` (identity) chỉ phụ thuộc `shared.ratelimit.RateLimiter`/`RateLimitProperties`; không có module mới; `ModularityTests` xanh.
- II (Ports & Adapters): Đạt. Port `shared/storage/FileStorage.java:15`; adapter `LocalDiskFileStorage.java:20-22` (`local`, matchIfMissing) và adapter giả `InMemoryFileStorage.java:16-18` (`fake`); cùng một bộ `FileStorageContractTest` cho cả hai. `RateLimiter` là interface, controller chỉ inject interface (`AuthController.java:40,48`).
- III (Free-First/YAGNI): Đạt. Không Redis/broker/thư viện mới; `LinkedHashMap` của JDK.
- IV (Test trọng yếu): Đạt. Rate limit có unit (`InMemoryRateLimiterTest`, 11) và IT Testcontainers (`ForgotPasswordRateLimitIT`, 3); `AuthorizationMatrixIT` tái cấu trúc giữ hành vi 001 qua `mirrorNewActors` (`AuthorizationMatrixIT.java:181-206`).
- V (Bảo mật): Đạt. Không migration, không secret (số tài khoản trong `payment-instructions` là văn bản mẫu); chặn path traversal 2 lớp (`FileStorage.java:27-43` + `LocalDiskFileStorage.java:31-36`).

**Tasks T001–T030**: cả 30 task đánh `[x]` đều có mã tương ứng (đã đối chiếu tệp: config yml, `.gitignore`, 19 mã `ErrorCode.java:32-54`, handler, ratelimit, storage, overload `notify`, forgot-password, matrix, `ApiTestSupport` clear + `createProspect`, types/client API, 19 thông điệp FE, 5 tệp MSW, placeholder, route lazy, menu, ForgotPasswordPage + test). Không phát hiện task đánh `[x]` mà thiếu.

**Kiểm bảo mật cụ thể**
- Path traversal: key rỗng, tuyệt đối, ổ đĩa `C:`, `\`, `\0`, đoạn rỗng/`.`/`..` bị từ chối; sau `normalize()` còn kiểm `startsWith(root)` và khác `root`. Test tham số hóa đủ ca (`LocalDiskFileStorageTest.java:31-49`). Đạt.
- Rate limit forgot-password: chạy trước `PasswordResetService` (`AuthController.java:119-125`), email chuẩn hóa `trim().toLowerCase(Locale.ROOT)`; email không tồn tại vẫn bị đếm (IT dùng `uniqueEmail()`); phản hồi 202/429 giống nhau cho email có/không có → không lộ email qua mã trạng thái. Email rỗng bỏ qua rate limit nhưng `requestReset` trả về ngay, không truy vấn DB (`PasswordResetService.java:40-42`). Đạt.
- Cờ `essential`: chỉ bỏ vế `isAwaitingGuardianConsent`; hậu tố `@invalid` và `existsByDedupeKey` vẫn chặn (`DispatchService.java:90-93`); chữ ký cũ gọi `false` (`:70`); 4 test riêng (`NotificationDispatchTest.java:75-111`). Đạt.
- `Retry-After`: chỉ đặt cho `RATE_LIMITED`, tối thiểu 1 (`GlobalExceptionHandler.java:40-43`); body cũng mang `retryAfterSeconds`. Đạt (xem F2 về CORS).
- `MaxUploadSizeExceededException` → 413 `FILE_TOO_LARGE` (`GlobalExceptionHandler.java:48-51`). Đạt ở mức unit (xem F7).

**Đánh giá các chỗ làm khác task**
- `InMemoryRateLimiter` dùng `LinkedHashMap` access-order + `synchronized` thay `ConcurrentHashMap` (`InMemoryRateLimiter.java:42-48,68-120`): CHẤP NHẬN. Cho LRU đúng nghĩa (đòi hỏi của SEC-12/R-18) mà không thêm phụ thuộc; mỗi thao tác O(limit) trong khóa, lượng gọi nhỏ, một instance. Đã ghi lý do trong Javadoc. Lưu ý khi U2 áp cho login (mọi lần đăng nhập đi qua một khóa toàn cục) — vẫn chấp nhận được ở quy mô demo.
- `LocalDiskFileStorage` không ghi `.meta`: CHẤP NHẬN. T014 cho phép phương án "trả từ bản ghi DB của module gọi"; data-model.md:136 đã có cột `content_type`; Javadoc port nói rõ (`FileStorage.java:12-13`). U3 phải lấy `Content-Type` từ bản ghi (đúng SEC-09/P-10).
- `.gitignore` neo gốc `/data/`, `/backend/data/`: CHẤP NHẬN, chặt hơn (không vô tình bỏ qua thư mục `data/` trong `frontend/src`), vẫn phủ cả hai cách chạy (`./data/files` từ gốc hoặc từ `backend/`).
- Menu thêm "Trang chào": CHẤP NHẬN, chính T028 liệt kê "Trang chào" trong nhóm `prospect: true`; cờ `onlyProspect` để học viên thường không thấy là hợp lý (`AppLayout.tsx:45,64-67`).
- `client.ts` thêm `API_BASE_URL` và `ApiError` đọc `Retry-After`: CHẤP NHẬN, thay đổi nhỏ, cần cho multipart; xem F2.
- `testMediaUrl` chỉ trả URL: CHƯA ỔN cho U3/U6 — xem F1.

## Findings (reviewer độc lập)

| # | Mức | Mô tả | Bằng chứng | Đề xuất sửa |
|---|-----|-------|-----------|-------------|
| F1 | NON-BLOCKING (major, phải chốt trước U3/U6) | `testMediaUrl()` trả URL thuần để gắn vào `<audio src>`, nhưng trình duyệt không gửi được header `Authorization` cho `<audio>`; access token chỉ giữ trong bộ nhớ và backend xác thực bằng `BearerTokenAuthenticationFilter` (chỉ đọc header). Khi U3 làm `GET /test-media/{id}` yêu cầu `isAuthenticated()` (T086) thì phát âm thanh sẽ 401. | `frontend/src/lib/api/tests.ts:129-132`; `frontend/src/lib/api/client.ts:61-62`; `backend/.../shared/security/SecurityConfig.java:82`; tasks.md T086 | Chốt một phương án trong plan/research trước U3: (a) FE `fetch` có Bearer → `Blob` → `URL.createObjectURL` (đơn giản, mất Range/stream nhưng 20 MB qua LAN vẫn đạt PERF-03 khó đảm bảo < 2 s); hoặc (b) endpoint cấp URL ký ngắn hạn (`?sig=…&exp=…`, HMAC, TTL vài phút) và cho `GET /test-media/{id}` chấp nhận chữ ký thay Bearer — giữ được Range 206. Đổi chữ ký `testMediaUrl` thành async trả URL dùng được. |
| F2 | NON-BLOCKING (minor) | Nhánh FE đọc header `Retry-After` chỉ chạy được với MSW: gọi khác origin (5173 → 8080), `Retry-After` không thuộc header CORS-safelisted và backend không khai `exposedHeaders`, nên `response.headers.get('Retry-After')` trả `null`. Hiện vẫn đúng vì body có `retryAfterSeconds`, nhưng test FE (`ForgotPasswordPage.test.tsx:33`, MSW `auth.ts:74-77`) chỉ kiểm nhánh header, không kiểm nhánh body mà môi trường thật dùng. | `frontend/src/lib/api/client.ts:46-50`; `frontend/src/mocks/handlers/auth.ts:74-77`; không có `exposedHeaders` trong `backend/src/main/java` | Thêm `Retry-After` vào `exposedHeaders` của cấu hình CORS, và cho MSW/test trả cả `retryAfterSeconds` trong body (hoặc thêm 1 test chỉ có body) để khớp hành vi backend thật. |
| F3 | NON-BLOCKING (minor) | `FileSystemImportTest` chỉ bắt `import java.nio.file.*` và `java.io.File` đúng tên (`File\b`): không bắt `java.io.FileInputStream`/`FileOutputStream`/`RandomAccessFile`/`FileReader`/`FileWriter`, không bắt tên đầy đủ dùng trực tiếp không qua import; danh sách module bỏ `scheduling`. Đúng chữ của NFR-PORT-01 nhưng hở tinh thần constitution II. | `backend/src/test/java/com/englishplatform/architecture/FileSystemImportTest.java:22-26` | Mở rộng regex thành `java\.(nio\.file\.|io\.(File|FileInputStream|FileOutputStream|RandomAccessFile|FileReader|FileWriter)\b)` và quét cả chuỗi không nằm sau `import`; thêm `scheduling` vào danh sách (hoặc quét mọi package trừ `shared/storage`). |
| F4 | NON-BLOCKING (minor) | NFR-SEC-10 yêu cầu **đúng 1** lời gọi `essential=true`, test hiện khẳng định `≤ 1` (đúng cho U1 vì U2 mới thêm lời gọi). Nếu U2 quên siết, ràng buộc "đúng 1 và đúng template verify-email" không được kiểm. | `backend/src/test/java/com/englishplatform/notification/internal/EssentialFlagUsageTest.java:45-46` | Ghi vào task U2 (cạnh T0xx tạo `IdentityNotificationListener`): đổi thành `hasSize(1)` và kiểm thêm đối số template là `"verify-email"`. |
| F5 | NON-BLOCKING (minor) | LRU khi đầy loại khóa ít dùng gần đây nhất: kẻ tấn công gửi > 100.000 email giả có thể đẩy bộ đếm của một email nạn nhân ra khỏi map rồi gửi tiếp 3 email đặt lại mật khẩu; `forgot-password` không có bucket theo IP. Đây là đánh đổi R-18 đã chọn (không chặn người thật, không OOM), rủi ro thấp, nhưng chưa ghi vào bảng rủi ro. Thiết kế SEC-12 "dọn theo lô mỗi lần `tryAcquire`" cũng không làm (chỉ `@Scheduled` 5 phút) — chấp nhận vì trần LRU đã chặn bộ nhớ. | `backend/.../shared/ratelimit/InMemoryRateLimiter.java:43-48,102-111`; `AuthController.java:120-124`; nfr.md:138 | Ghi đánh đổi vào nfr.md RK-10 (hoặc Complexity Tracking). Tùy chọn: thêm bucket `forgot-ip` (vd. 30/IP/giờ, dùng lại cơ chế `register-per-ip-hour`) để việc làm đầy map tốn nhiều IP. |
| F6 | NON-BLOCKING (minor) | `LocalDiskFileStorage.put` bỏ qua tham số `size` khai báo và chép không giới hạn; trần 20 MB chỉ dựa vào giới hạn multipart của servlet. Lời gọi không qua HTTP (job, import sau này) có thể ghi tệp tùy ý lớn. | `backend/.../shared/storage/LocalDiskFileStorage.java:40-49`; `FileStorage.java:17-18` | Chép tối đa `size + 1` byte (vd. `in.transferTo` qua `BoundedInputStream` tự viết) và ném `BusinessException(FILE_TOO_LARGE)` nếu vượt hoặc khác `size`; thêm 1 ca vào `FileStorageContractTest`. |
| F7 | NON-BLOCKING (minor, theo dõi ở U3) | Mới kiểm 413 ở mức unit (gọi thẳng handler). Với Tomcat, `server.tomcat.max-swallow-size` mặc định 2 MB: tệp vượt 21 MB có thể bị đóng kết nối trước khi trả 413, trình duyệt thấy lỗi mạng thay vì `FILE_TOO_LARGE`. | `backend/src/main/resources/application.yml:35-38`; `GlobalExceptionHandlerTest.java:58-61` | Ở U3 viết IT tải 21 MB → 413 như nfr SEC-08 đã yêu cầu; nếu thấy reset kết nối thì đặt `server.tomcat.max-swallow-size: 25MB` (hoặc `-1`). FE `uploadTestMedia` nên kiểm `file.size > 20 MB` trước khi gửi. |
| F8 | NON-BLOCKING (info) | `AppLayout` gọi `GET /me/student-status` cho mọi học viên nhưng endpoint chỉ có từ U2; với backend thật hiện trả 404 (đã xử lý êm: `retry: false`, giữ menu thường). Không có test cho hàm lọc `visibleNav`. | `frontend/src/app/AppLayout.tsx:64-85` | Không cần sửa ở U1; U2 thêm test Vitest cho menu khi `prospect: true/false/lỗi`. |

Tổng: 0 BLOCKING, 8 NON-BLOCKING (1 major phải chốt trước U3/U6: F1).

**Verdict đề xuất: PASS_WITH_NOTES** — Build/test xanh, không vi phạm MUST nào của constitution, đủ T001–T030 và acceptance của U1; các ghi chú (đặc biệt F1 về xác thực khi phát âm thanh) cần xử lý ở các unit sau, không chặn U1.
