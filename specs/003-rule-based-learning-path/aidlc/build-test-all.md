# Build & Test Report — ALL — 003 Lộ trình theo luật từ test đầu vào

- **Ngày (UTC)**: 2026-12-08, chạy từ 15:52 đến 16:30 UTC (giờ VN 22:52 đến 23:30)
- **Unit**: ALL (U1–U5; lần verify cuối, gồm phần nợ U3 và U5 bị hoãn do chế độ nước rút, và T047 k6)
- **Tasks trong phạm vi**: T001–T048. Hoàn thành 47/48 theo `tasks.md`. T047 vẫn `[ ]`: đã chạy trong lần verify này nhưng **không đạt ngưỡng** (xem mục 2.4)
- **Môi trường**: Windows 11, laptop 8 GB RAM, nhánh `feat/003-rule-based-learning-path` (HEAD `6828a08`). JDK 21.0.12 (`JAVA_HOME="/c/Program Files/Java/jdk-21.0.12"`), Docker Desktop (Testcontainers PostgreSQL 16). Maven, vitest, Playwright và k6 chạy tuần tự, không chồng nhau.
- **Cây làm việc thay đổi giữa chừng**: lúc 15:57–15:58 UTC, trong khi `mvnw verify` đang chạy, có người hoặc agent khác sửa 4 file (không phải agent verify): `LearningNotificationListener.java` và `learning-path-approved.html` (đổi câu chữ thông báo duyệt lộ trình), `NotificationBell.test.tsx` (câu chữ khớp theo), `PathDraftApprovalIT.java` (thêm ca `anonymizationRemovesArchivedAndDraftAndBlocksWrites`). Lần `verify` đầy đủ đã biên dịch trước lúc sửa nên chưa có các thay đổi này. Vì vậy tôi chạy lại các test BE liên quan trên cây hiện tại (mục 2.1, dòng "chạy lại có mục tiêu"). Vitest, Playwright và k6 chạy sau 16:00 nên đã gồm các thay đổi này.

## 1. Build

| Thành phần | Lệnh | Kết quả | Ghi chú |
|------------|------|---------|---------|
| Backend | `cd backend && ./mvnw -B verify` | PASS: `BUILD SUCCESS`, `Total time: 07:55 min`, exit 0 (15:52–16:00 UTC) | Gồm compile, surefire và failsafe |
| Backend format | `cd backend && ./mvnw -B -q spotless:check` | **FAIL trên cây làm việc** (exit 1). 2 file bị báo: `LearningNotificationListener.java` và `PathDraftApprovalIT.java` | Diff thay cả file (`@@ -1,374 +1,374 @@`). `git ls-files --eol` cho thấy 2 file này có `w/lf`, trong khi các file `.java` còn lại có `w/crlf` (`core.autocrlf=true`). Đây chính là 2 file vừa bị sửa giữa chừng. Kiểm thêm: clone tạm HEAD `6828a08` vào scratchpad (checkout mới ra CRLF) rồi chạy `./mvnw -B -q spotless:check`, kết quả **PASS** (exit 0). Kết luận: lỗi chỉ do kiểu xuống dòng của file chưa commit, nội dung đã đúng format. Clone tạm đã xóa sau khi kiểm |
| Frontend lint | `cd frontend && npm run lint` (`oxlint src`) | PASS (exit 0): 0 lỗi, 16 cảnh báo | Cảnh báo cùng loại như các lần trước (`react(purity)`, `set-state-in-effect`, `only-export-components`). U1 và U4 có 17 cảnh báo |
| Frontend format | `cd frontend && npx prettier --check src` | PASS: "All matched files use Prettier code style!" | Kiểm toàn bộ `src`, không chỉ file của unit |
| Frontend typecheck + build | `cd frontend && npm run build` (`tsc -b && vite build`) | PASS (exit 0), "✓ 2828 modules transformed", "built in 2.26s" | Cảnh báo có sẵn từ trước: chunk lớn hơn 500 kB |
| Image backend cho perf | `docker compose -f docker-compose.perf.yml up -d --build --wait postgres mailpit backend` | PASS: 3 container Healthy | Build từ cây làm việc |

## 2. Test

### 2.1 Backend

| Bộ test | Lệnh | Pass / Fail / Skip | Ghi chú |
|---------|------|--------------------|---------|
| Unit (surefire) | `./mvnw -B verify` | **484 / 0 / 0** (Errors 0) | U3 có 464. Gồm `PathDraftGeneratorTest` 12, `PathDraftListenerTest` 6, `PathDraftPropertiesTest` 9, `LearningPathDraftTest` 3, `LearningNotificationListenerTest` 25, `ModularityTests` 3 (cả nhóm đều 0 lỗi) |
| IT (failsafe, Testcontainers) | `./mvnw -B verify` | **387 / 0 / 0** (Errors 0) | U3 có 382. Gồm `PathDraftFoundationIT` 5, `PathDraftGenerationIT` 8, `PathDraftApprovalIT` 6 (bản trước khi sửa giữa chừng), `PathDraftRegenerateIT` 5, `AuthorizationMatrixIT` 7, `AttemptSubmitQueryCountIT` 1 (≤ 10 câu SQL, PERF-02) |
| Chạy lại có mục tiêu trên cây hiện tại | `./mvnw -B verify -Dtest='LearningNotificationListenerTest,ModularityTests' -Dsurefire.failIfNoSpecifiedTests=false -Dit.test='PathDraft*IT,AuthorizationMatrixIT,AttemptSubmitQueryCountIT' -Dfailsafe.failIfNoSpecifiedTests=false` | Unit **28 / 0 / 0**, IT **33 / 0 / 0**. `BUILD SUCCESS`, 04:29 min (16:25–16:30 UTC) | Chạy sau khi 4 file đã bị sửa. `PathDraftApprovalIT` lúc này có **7 / 0 / 0** (đã gồm ca ẩn danh mới); `LearningNotificationListenerTest` 25/0/0 với câu chữ mới. Không còn test nào khẳng định câu chữ cũ (đã `grep`) |
| Toàn bộ BE trên cây hiện tại | — | NOT RUN | Chỉ chạy lại các bộ liên quan tới 4 file bị sửa. Các test khác không phụ thuộc vào các thay đổi này |

### 2.2 Frontend

| Bộ test | Lệnh | Pass / Fail / Skip | Ghi chú |
|---------|------|--------------------|---------|
| Vitest toàn bộ, lần 1 | `cd frontend && npx vitest run` (sau khi maven đã xong) | **469 / 0 / 0** (74/74 file), exit 0, Duration 119.86s | Không có ca timeout. Ca `AttemptPage.test.tsx` từng chập chờn ở U1/U4 lần này xanh ngay lần đầu, nên không cần chạy riêng lại. Có gồm `NotificationBell.test.tsx` bản đã sửa |

### 2.3 E2E Playwright (T046)

| Bộ test | Lệnh | Pass / Fail / Skip | Ghi chú |
|---------|------|--------------------|---------|
| `self-signup-placement` | `cd frontend && npx playwright test self-signup-placement` | **2 / 0 / 0** (39.9s), exit 0 | Stack local theo quickstart: `docker compose up -d --wait postgres mailpit` (dev), `./mvnw spring-boot:run -Dspring-boot.run.profiles=local,demo-seed` (Started sau 18.3s), `npm run dev`. Hai ca: "tự đăng ký tới hướng dẫn thanh toán (máy tính)" 28.1s và "(360×740)" 9.8s. Chạy trên volume dev `my-project_pgdata`, nên DB dev có thêm học viên tự đăng ký. Sau khi chạy đã tắt backend và frontend, dừng container dev (trước đó chúng cũng ở trạng thái Exited) |

### 2.4 Thử tải k6 (T047, NFR-PERF-02)

Lệnh (chạy trong `perf/`, theo `perf/README.md` phần placement). Mỗi lần chạy đều làm lại từ đầu: `down -v`, dựng stack, seed:

```bash
docker compose -f docker-compose.perf.yml up -d --build --wait postgres mailpit backend
docker compose -f docker-compose.perf.yml exec -T postgres psql -U app -d english -v ON_ERROR_STOP=1 -v policy_version=2026-12 < seed-placement.sql
MSYS_NO_PATHCONV=1 docker compose -f docker-compose.perf.yml --profile run run --rm \
  -e SUMMARY=/perf/results/placement-2026-12-08-runN-summary.json k6 run /perf/placement-attempt.js > results/placement-2026-12-08-runN.txt
docker compose -f docker-compose.perf.yml down -v
```

Cấu hình mặc định giống run2 ngày 2026-11-29: `TAKERS=50`, `RAMP=30s`, `SUBMITTERS=20` × 5 lượt, `DURATION=5m`. Docker stats lấy mẫu mỗi 5 giây vào `-docker-stats.txt`.

| Yêu cầu | 2026-11-29 run2 (mốc) p95 / p99 | 2026-12-08 run1 p95 / p99 | 2026-12-08 run2 p95 / p99 | Ngưỡng |
|---|---|---|---|---|
| `submit` (`POST /attempts/{id}/submit`), 100 lượt | 589,3 / 617,8 ms | **998,2 / 1.010 ms** | **1.210 / 1.320 ms** | p95 < 500, p99 < 1000 ms: **trượt cả hai lần** |
| `save`, khoảng 21.500 lượt | 22,3 / 36,9 ms | 27,2 / 61,4 ms (21.558) | 51,9 / 118,6 ms (21.524) | p95 < 200 ms: đạt |
| `view`, khoảng 390 lượt | 83,3 / 136,9 ms | 92,8 / 164,6 ms (395) | 234,2 / 401,1 ms (393) | p95 < 500 ms: đạt |
| `start`, 150 lượt | 162,8 / 251,4 ms | 259,6 / 326,8 ms | 402,2 / 542,4 ms | p95 < 500 ms: đạt |
| Lỗi 5xx / mã ngoài dự kiến / `http_req_failed` | 0 / 0 / 0 % (22.305 req) | 0 / 0 / 0 % (22.373 req) | 0 / 0 / 0 % (22.337 req) | 0: đạt |
| Kết thúc k6 | exit 99 (`submit` vượt ngưỡng) | exit 99, `thresholds on metrics 'http_req_duration{name:submit}' have been crossed` | exit 99, cùng thông báo | |
| Backend: bộ nhớ cao nhất / CPU cao nhất | 537 MiB / khoảng 310 % | 609,6 MiB / 333 % | 556,1 MiB / 535 % | Giới hạn 1 GiB. 0 lần OOM, `RestartCount` 0 |

Tệp kết quả (`perf/results/`): `placement-2026-12-08-run1.txt`, `-run1-summary.json`, `-run1-docker-stats.txt` và bộ ba tương ứng cho `run2`. Hai file summary không chứa `setup_data` hay token (`grep` cho 0 kết quả). Stack đã `down -v`: không còn container hay volume `perf`.

Kiểm DB perf sau run2, trước khi `down -v`:
- `test_attempt`: 100 lượt `AWAITING_GRADING` và 50 lượt `IN_PROGRESS`
- `learning_path`: 0 dòng
- `event_publication`: 0 dòng

Bài test perf có 2 câu tự luận, nên khi nộp, lượt làm chưa chấm xong toàn bộ và chưa phát `TestAttemptCompleted`. Do đó `PathDraftListener` (bộ sinh nháp của 003) **không chạy** trong bài đo. Tức là bài đo này không đo được tác động của việc sinh nháp lên nộp bài, và cũng không thể quy phần chậm hơn so với mốc 29/11 cho bộ sinh nháp.

Ghi chú khi chạy:
- Lần chạy k6 đầu tiên (16:10 UTC) lỗi ngay khi khởi động (exit 255): Git Bash đổi `/perf/placement-attempt.js` thành `C:/Program Files/Git/perf/placement-attempt.js`. Chưa có request nào được gửi, seed còn nguyên. Tôi chạy lại với `MSYS_NO_PATHCONV=1`, và bản chạy lại này ghi đè file `run1` của lần lỗi.
- File `.txt` lần này có thêm nhiều dòng tiến độ của k6 (vì không có TTY), nên dài hơn bản 29/11. Phần tổng kết nằm ở cuối file.

## 3. Review độc lập (theo constitution)

| Nguyên tắc | Kết quả (Đạt / Vi phạm / N/A) | Bằng chứng (file:dòng) |
|------------|-------------------------------|------------------------|
| I. Modular Monolith | Đạt | `ModularityTests` 3/0/0 (cả verify đầy đủ lẫn lần chạy lại). `PathDraftListener.java:3` chỉ nghe `learning.LearningEvents.TestAttemptCompleted` (package gốc). `notification` nhận event qua `LearningNotificationListener` |
| II. Provider-Agnostic | Đạt | Bộ sinh là hàm thuần, không gọi dịch vụ ngoài, không dùng AI. Email đi qua `DispatchService` và template `templates/email/learning-path-approved.html` |
| III. Free-First & YAGNI | Đạt | Không thêm hạ tầng hay thư viện. `@Async` + `@TransactionalEventListener` (`PathDraftListener.java:38-40`) dùng executor có sẵn (`shared/config/AsyncConfig.java`) |
| IV. Kiểm thử nghiệp vụ trọng yếu | Đạt, có ghi chú | BE 484 unit + 387 IT xanh. 5 IT `PathDraft*` chạy trên PostgreSQL thật. `AuthorizationMatrixIT` 7/0/0. E2E 2/2. Ghi chú: ngưỡng hiệu năng PERF-02 trên k6 không đạt (mục 2.4) |
| V. Bảo mật & Dữ liệu cá nhân | Đạt | Endpoint dùng `@PreAuthorize("isAuthenticated()")` (`PathDraftController.java:102,115,126,135`), còn kiểm vai trò và 404 do `PathDraftAccess` làm, có `AuthorizationMatrixIT` và `PathDraftFoundationIT` làm bằng chứng. Ca ẩn danh xóa nháp và bản lưu trữ, chặn ghi: `PathDraftApprovalIT` 7/0/0 trên cây hiện tại. Migration mới, không sửa migration cũ (`V202611301000__learning_path_draft.sql`) |

## 4. Phát hiện

| # | Mức độ | Mô tả | File | Đề xuất |
|---|--------|-------|------|---------|
| 1 | **Cao** | T047 / NFR-PERF-02 không đạt: `submit` p95 = 998 ms (run1) và 1.210 ms (run2), vượt ngưỡng 500 ms; p99 cũng vượt 1 s ở cả hai lần. Cả hai lần đều chậm hơn mốc 29/11 (589 ms, mốc này cũng đã trượt). Code sinh nháp của 003 không chạy trong bài đo (0 `TestAttemptCompleted`), nên phần chậm thêm chưa có nguyên nhân rõ. Có thể do tải máy: CPU backend lên tới 535 % ở run2, và k6, backend, Postgres cùng chạy trên một laptop. **Chưa đo để xác nhận** | `perf/results/placement-2026-12-08-run{1,2}*` | Giữ T047 `[ ]`. Đo lại trên VPS (T241) hoặc trên máy rảnh. Nếu vẫn vượt ngưỡng thì profile `doSubmit`/`grade` khi có 20 lượt nộp đồng thời. Cập nhật mục "Kết quả" của `perf/README.md` sau khi có số liệu chốt |
| 2 | Trung bình | Kịch bản `perf/placement-attempt.js` với `seed-placement.sql` (có 2 câu tự luận) không bao giờ kích hoạt sinh nháp, nên T047 không đo được ý chính của PERF-02 (sinh nháp chạy sau commit, không làm chậm nộp bài). Hiện chỉ `AttemptSubmitQueryCountIT` (≤ 10 SQL, xanh) kiểm phần này | `perf/seed-placement.sql`, `perf/placement-attempt.js` | Nếu cần chứng minh bằng số đo, thêm một biến thể bài test chỉ có câu trắc nghiệm để mỗi lượt nộp đều sinh nháp |
| 3 | Trung bình | Có người hoặc agent khác sửa 4 file ứng dụng lúc 15:57–15:58 UTC, khi verify đang chạy (chưa commit): đổi câu chữ thông báo/email duyệt lộ trình, và thêm ca ẩn danh vào `PathDraftApprovalIT`. Lần verify đầy đủ không gồm các thay đổi này. Phần liên quan đã chạy lại và xanh (mục 2.1) | 4 file nêu ở đầu báo cáo | Người sở hữu thay đổi cần commit. Nếu muốn có một con số verify đầy đủ khớp đúng commit cuối thì chạy lại `./mvnw -B verify` sau khi commit |
| 4 | Thấp | `spotless:check` đỏ trên cây làm việc vì 2 file vừa sửa được ghi với LF trong khi `core.autocrlf=true`. HEAD sạch | `LearningNotificationListener.java`, `PathDraftApprovalIT.java` | Chạy `./mvnw spotless:apply` hoặc để git chuẩn hóa khi commit. Nếu thấy cần, đặt `<lineEndings>` cố định trong cấu hình spotless ở `backend/pom.xml` |
| 5 | Thấp | Lệnh k6 trong `perf/README.md`, khi chạy từ Git Bash, bị đổi đường dẫn `/perf/...` và hỏng (exit 255) | `perf/README.md` | Ghi thêm `MSYS_NO_PATHCONV=1` (hoặc khuyên chạy từ PowerShell) vào README |
| 6 | Thông tin | `spotless:check` vẫn chưa gắn vào phase `verify` (như build-test-U1 #2) | `backend/pom.xml` | Như đề xuất ở U1 |
| 7 | Thông tin | Playwright chạy trên DB dev `my-project_pgdata`, nên DB này có thêm 2 học viên tự đăng ký | — | Không cần làm gì, hoặc dùng DB mới trước buổi demo |

## 5. Review độc lập U3 + U5 (aidlc-reviewer)

Constitution 1.1.0: đạt mọi MUST (ranh giới module, provider-agnostic, YAGNI, test trọng yếu, phân quyền 404, migration). Acceptance S-US2.2–S-US2.5, S-US3.1/3.2, S-X.1 và U5 đạt. Finding chuyển từ U1 (F8, F9) và U2 (F1–F5, F7) đã sửa.

| # | Mức | Finding | Xử lý |
|---|-----|---------|-------|
| R1 | non-blocking | k6 PERF-02 (T047) chưa chạy | Đã chạy, trượt trên laptop (mục 4 #1); chuyển đo trên VPS cùng T241 |
| R2 | non-blocking | Chưa đo tay NFR-UX-01 / SC-P03 (< 10 phút) | Để lại, đo cùng phiên thử T242 |
| R3 | non-blocking | Thiếu IT ẩn danh hóa cho U3 (ARCHIVED + DRAFT, 409 `ANONYMIZED`) | **Đã sửa**: `PathDraftApprovalIT.anonymizationRemovesArchivedAndDraftAndBlocksWrites` (xanh). Bản nháp đã xóa → 404; sinh lại và ghi lên bản nháp lọt vào sau → 409 `ANONYMIZED` |
| R4 | info | `GET /path-drafts` trả 403 cho học viên, `nfr.md:30` ghi 404 | Giữ hành vi (quyết định T042); sửa tài liệu sau |
| R5 | info | Khóa chống đua ẩn danh hóa chưa có test song song | **Đã sửa** 2026-12-09: `PathDraftApprovalIT.anonymizationWaitsForInFlightDraftAndRemovesIt` — giữ khóa + chèn nháp chưa commit, ẩn danh, khẳng định listener chờ khóa advisory rồi xóa hết (xanh) |
| R6 | info | Thông báo duyệt luôn ghi "Giáo viên đã…" kể cả khi giáo vụ duyệt | **Đã sửa**: câu trung tính ở in-app + email, `NotificationBell.test.tsx` khớp theo |
| R7 | info | `regenerate` khóa trước khi kiểm quyền | **Đã sửa** 2026-12-09: `PathDraftService.regenerate` gọi `access.require` trước khóa, `requireNotAnonymized` sau khóa |
| R8 | info | Văn bản T021/T023/T025 chưa khớp quyết định U2 | Không làm |
| R9 | info | E2E chưa có bước sửa nháp | **Đã sửa** 2026-12-09: `self-signup-placement.spec.ts` thêm bước học viên chưa thấy nháp trước khi duyệt, giáo viên sửa mục tiêu + lưu, học viên thấy bản đã sửa; Playwright 2/2 |

## 6. Verdict

**PASS_WITH_NOTES** (người dùng duyệt 2026-12-08). Test chức năng xanh hết; R3, R6 đã sửa và chạy lại xanh, spotless sạch sau `spotless:apply`. T047 trượt trên laptop nhưng `submit` đã vượt ngưỡng từ 29/11 (589 ms, trước 003) và kịch bản không chạy tới code 003, nên không chặn đóng feature; T047 chuyển đo trên VPS cùng T241.

Đánh giá ban đầu của quality agent (trước khi duyệt): **FAIL**: toàn bộ test chức năng đều xanh (BE 484 unit + 387 IT, phần chạy lại trên cây hiện tại 28 + 33, vitest 469/469, Playwright 2/2, lint, prettier và build sạch). Lý do FAIL: T047 trượt NFR-PERF-02, `submit` p95 998–1.210 ms so với ngưỡng 500 ms trên laptop, trong khi bài đo không chạy tới code sinh nháp của 003. Cần đo lại trên VPS hoặc trên máy rảnh trước khi đóng T047.
