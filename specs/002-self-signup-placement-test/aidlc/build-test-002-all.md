# Build & Test Report — Polish (toàn feature) — 002-self-signup-placement-test

- **Ngày (UTC)**: 2026-11-29 (~14:00–15:05 UTC)
- **Phạm vi**: Polish T207–T213 và phần còn lại của T238. Nhánh `feat/002-self-signup-placement-test`, HEAD `4cdbceb`
  cộng các thay đổi chưa commit của đợt này (không commit).
- **Tasks**: T208, T209, T210, T211, T212, T213, T238 đánh `[x]`. **T207 để `[ ]`**: kịch bản, seed, README và kết quả
  đã có, nhưng hai lần chạy đều trượt một ngưỡng (mục 4).
- **Môi trường**: Windows 11, JDK 21.0.12, Node v22.21.0, Docker Desktop 29.8.2, Playwright 1.64.1 (Chrome),
  k6 0.57.0 (image `grafana/k6:0.57.0`), Caddy 2 (image `caddy:2`). Mọi số dưới đây là kết quả quan sát được trong đợt
  chạy này.

## 1. Build và test tự động (T212)

| Thành phần | Lệnh | Kết quả |
|---|---|---|
| Backend | `cd backend && ./mvnw -B spotless:apply verify` | **PASS** — BUILD SUCCESS, 8 phút 01 giây. Unit 418/0/0, IT 351/0/0 (pass/fail/skip). `ModularityTests` 3/3. `spotless:apply` không đổi tệp nào ngoài tệp của đợt này |
| FE lint | `npm run lint` | **PASS** — exit 0, 0 lỗi, 17 cảnh báo (đều có từ trước, cùng số với báo cáo U4) |
| FE format | `npx prettier --check src` (+ `npx prettier --check e2e`) | **PASS** — "All matched files use Prettier code style!" |
| FE test | `npm run test -- --run` (chạy sau khi backend xong, không chạy song song) | **PASS** — 345/345, 89,2 giây |
| FE build | `npm run build` | **PASS** — cảnh báo chunk > 500 kB của `ClassroomPage` có từ 001 |

IT mới trong đợt: `identity/ForwardedHeadersRateLimitIT` (T238). `AuthorizationMatrixIT` có thêm dòng (T209), chạy
riêng 7/7 và trong `verify`.

## 2. T238 — IP thật sau Caddy (NFR-SEC-13)

- `SERVER_FORWARD_HEADERS_STRATEGY: framework` đã có ở `deploy/docker-compose.prod.yml` và `deploy/docker-compose.demo.yml`.
- `caddy validate` (image `caddy:2`, `DOMAIN=example.com`) trên `deploy/Caddyfile`: **Valid configuration**.
- Chạy thật Caddyfile của dự án (`DOMAIN=http://:80`) trước một upstream giả tên `backend:8080` trả lại các header nhận
  được. Client gửi `X-Forwarded-For: 1.2.3.4`, `Forwarded: for=5.6.7.8`, `X-Real-IP: 9.9.9.9`, `X-Forwarded-Port: 1`;
  backend nhận `xff=[172.20.0.1] fwd=[] real=[] port=[]`. Caddy **ghi đè** `X-Forwarded-For` bằng IP thật của client
  (gateway Docker) và xóa ba header còn lại.
- IT `ForwardedHeadersRateLimitIT` (`@TestPropertySource server.forward-headers-strategy=framework`): mọi request cùng
  `remoteAddr` của proxy, khác `X-Forwarded-For`. Client A: 5 lần 202, lần 6 nhận 429 `RATE_LIMITED`. Client B ngay sau
  đó: 5 lần 202, lần 6 nhận 429. **PASS** (1/1). Nếu header bị bỏ qua, lần đầu của B đã nhận 429.

## 3. T209 — rà ma trận phân quyền (NFR-SEC-01)

Đối chiếu từng dòng của `contracts/rest-api.md` (gồm `POST /tests/{id}/preview/score`, `GET /consultation-requests?studentId=`,
`GET /test-media/{assetId}` sau review U8 F5) với `AuthorizationMatrixIT`. Mọi mapping đã có dòng cho đủ 7 actor. Thêm
`rowsAudit002` cho các nhánh quyền chưa có dòng riêng:

| Dòng mới | Được | Từ chối |
|---|---|---|
| `GET /tests/{id}` (bài thư viện đã xuất bản của giáo vụ) | A, T, OT, G | S, OS, P → 403 |
| `POST /tests/{id}/duplicate` (bài thư viện) | A, T, OT, G | S, OS, P → 403 |
| `PUT /tests/{id}/draft`, `POST /tests/{id}/publish` (bài thư viện) | A | T, OT, G → 404; S, OS, P → 403 |
| `GET /attempts/{id}` (lượt `ASSIGNMENT`) | S, A, T (giáo viên phụ trách) | OT, OS, P, G → 404 |
| `PUT /attempts/{id}/answers/{qid}/grade` (lượt `ASSIGNMENT`) | A, T | OT, G → 404; S, OS, P → 403 |
| `GET /test-media/{assetId}` (bài giao, đã bắt đầu lượt) | A, S | T, OT, OS, P, G → 404 |

Kiểm "thiếu dòng thì đỏ" (`everyEndpointIsInTheMatrix`) và "dòng thiếu actor thì đỏ" (`everyRowCoversEveryActor`) vẫn bật.
Kết quả: `AuthorizationMatrixIT` 7/7 **PASS**.

## 4. T207 — k6 làm test đầu vào (NFR-PERF-01, 02, 04)

Stack `perf/docker-compose.perf.yml` (backend `mem_limit: 1g`, image build từ `backend/Dockerfile`), seed
`perf/seed-placement.sql` (bài 60 câu: 40 một đáp án, 10 nhiều đáp án, 2 nhóm nghe × 2 câu, 2 nhóm đọc × 2 câu,
2 tự luận; 300 học viên), kịch bản `perf/placement-attempt.js`. k6, backend, PostgreSQL cùng một laptop, không qua Caddy.
Kết quả lưu ở `perf/results/placement-2026-11-29-run{1,2}.txt`, `-summary.json`, `-docker-stats.txt`.

| Yêu cầu | Lần 1: 50 VU vào cùng lúc, JVM vừa khởi động | Lần 2: 50 VU vào dần 30 giây | Ngưỡng |
|---|---|---|---|
| `save` | p95 24,3 ms, p99 44,5 ms (20.700) | p95 22,3 ms, p99 36,9 ms (21.492) | p95 < 200 ms — đạt cả hai |
| `view` | p95 **691,5 ms**, p99 934,8 ms (350) | p95 83,3 ms, p99 136,9 ms (393) | p95 < 500 ms |
| `submit` | p95 494,4 ms, p99 536,1 ms (100) | p95 **589,3 ms**, p99 617,8 ms (100) | p95 < 500, p99 < 1000 ms |
| `start` (ngưỡng phụ) | p95 **1.320 ms** (150) | p95 162,8 ms (150) | p95 < 500 ms |
| 5xx / mã ngoài dự kiến | 0 / 0 trên 21.470 request | 0 / 0 trên 22.305 request | 0 |
| Bộ nhớ backend cao nhất | 626 MiB / 1 GiB | 537 MiB / 1 GiB | |

- **Không lần nào đạt đủ ngưỡng.** Lần 1 (bản đầu của kịch bản, 50 VU cùng lúc) trượt `view` và `start`. Sau đó kịch
  bản đổi sang cho VU vào dần trong 30 giây (`RAMP`); lần 2 đạt `view`, `start`, nhưng `submit` p95 = 589 ms.
- Đo thêm trên backend đã nóng, một người dùng: 5 lượt nộp liên tiếp `submit` p95 35 ms, `view` 11 ms, `save` 20 ms;
  `GET /attempts/{id}` gọi tay 10 lần 7–9 ms. Nhiều khả năng đuôi chậm của `submit` là do 20 VU làm cùng nhịp nên nộp
  gần như đồng thời; chưa đo để xác nhận nguyên nhân.
- Bản đầu ghi token của `setup()` vào tệp `--summary-export`; đã xóa `setup_data` khỏi tệp lần 1 và thêm `handleSummary`
  để lần sau không ghi token. Tệp cũ `perf/results/summary.json` (T141, đã commit) vẫn chứa 100 JWT của stack thử tải.
- Cần quyết định: chấp nhận số laptop, đo lại trên VPS (T241), hay tối ưu `submit` trước.

## 5. T208 — Playwright smoke tự đăng ký

Môi trường: `docker compose -p qs002 up -d postgres mailpit` (project riêng, không đụng volume dev), backend
`./mvnw spring-boot:run -Dspring-boot.run.profiles=local,demo-seed` với `VIDEO_PROVIDER=fake` và `STORAGE_LOCAL_DIR` ở
thư mục tạm, `npm run dev`.

| Lần | Lệnh | Kết quả |
|---|---|---|
| 1 | `npx playwright test e2e/self-signup-placement.spec.ts` | 0/2 — assertion sai của test: mong "Đang chờ chấm" ở Viết, nhưng test bỏ trống câu tự luận nên Viết được chấm ngay (`0/5`, "Dưới A1"). Sửa assertion: mỗi kỹ năng có câu (Nghe, Đọc, Ngữ pháp và từ vựng, Viết) có mức CEFR |
| 2 | như trên | **2/2 PASS** — máy tính 1280×900 10,2 giây; 360×740 9,2 giây (có kiểm không cuộn ngang ở từng màn) |
| Thêm | `npx playwright test e2e/placement-attempt.spec.ts e2e/test-authoring.spec.ts` | **2/2 PASS** (48,8 giây và 10,2 giây) |

Luồng của spec: `/register` → link `/verify-email?token=` từ API Mailpit → "Xác thực thành công" → đăng nhập → `/student/welcome`
→ "Làm test thử" → bắt đầu, trả lời 2 câu, nộp → bảng "Kết quả theo kỹ năng" 5 dòng có CEFR → `/student/consultation`
gửi yêu cầu → "Yêu cầu đang mở" → `/student/offerings` đăng ký gói đầu tiên → "Đã đăng ký gói học" + "Hướng dẫn thanh toán".

## 6. T211 — kích thước bundle khởi tạo (NFR-PERF-08)

"Trước": build ở `main` 59f6165 (merge-base của nhánh với `main`, trước feature 002) trong worktree tạm
`git worktree add --detach <scratchpad>/fe-before 59f6165` → `npm ci` → `npm run build`; worktree đã gỡ
(`git worktree remove --force`). "Sau": build ở cây làm việc hiện tại. Đo bằng `gzip -9` trên tệp mà `dist/index.html`
nạp (1 entry, 8 `modulepreload`, 1 CSS).

| Đại lượng | Trước (59f6165) | Sau | Chênh |
|---|---|---|---|
| `index-*.js` gzip (gzip -9) | 140.691 B | 141.864 B | **+1.173 B** |
| `index-*.js` gzip (log Vite) | 142,50 kB | 143,66 kB | +1,16 kB |
| Tổng JS khởi tạo (9 tệp) gzip | 161.546 B | 165.404 B | +3.858 B |
| CSS khởi tạo gzip | 10.233 B | 11.300 B | +1.067 B |
| Tổng bundle khởi tạo | 171.779 B | 176.704 B | **+4.925 B (≈ 4,8 KiB)** |

- Ngưỡng ≤ 15 KB: **ĐẠT**.
- `@dnd-kit`: chuỗi `DndDescribedBy|DndLiveRegion` chỉ có trong `TestEditorPage-1eFosfuk.js` (85,76 kB, gzip 27,25 kB,
  nạp lazy); bản trước không có tệp nào. Không cần sửa.

## 7. T210 — sao lưu `data/files` cùng DB, diễn tập khôi phục (NFR-REL-10)

- `deploy/backup.sh` tạo cặp `english_<mốc>.dump` + `files_<mốc>.tar.gz` (tar sau dump), đẩy cả hai lên R2, giữ 7 cặp trên
  R2 và 2 trên VPS, báo lỗi nếu không thấy `/data/files`. `deploy/restore.sh` tải và giải nén gói tệp cùng mốc: khôi phục
  đè (`--db english --yes`) thay `/data/files`, khôi phục vào CSDL khác thì giải nén ra `/tmp/restore_files_<csdl>`.
  `deploy/drill.sh` so thêm số tệp. `docker-compose.prod.yml` thêm volume `files` cho backend (`STORAGE_LOCAL_DIR=/data/files`)
  và gắn vào `backup`; `backend/Dockerfile` tạo `/data/files` thuộc user `app` để volume trống ghi được khi chạy không root.
- Diễn tập local: `docker-compose.prod.yml` + override tạm (`adobe/s3mock` thay R2, profile `demo-seed`, `VIDEO_PROVIDER=fake`,
  không chạy `web`), `deploy/.env` tạm (đã xóa). Backend chạy uid 10001 ghi được tệp âm thanh seed vào volume.
  `./drill.sh`: **ĐẠT** trong 12 giây — 6/6 bảng khớp (user_account 8, student_profile 4, enrollment 4, session 15,
  payment 0, notification 0), `data/files` 1/1 tệp.
- Thêm: dừng backend, xóa sạch `/data/files`, `restore.sh latest --db english --yes`, chạy lại backend:
  `GET /test-media/9fe49491-…` → 200, 33.360 B, SHA-256 `4ea36efe…2976` trùng bản trước khi xóa. 0 asset mất.
- Image `minio/minio` (Docker Hub) và `quay.io/minio/minio` không kéo được nên dùng `adobe/s3mock`.
- Tài liệu: `deploy/README.md` (mục 5, 6, bảng diễn tập), `README.md` gốc (bảng cấu hình 002, lệnh Playwright và k6),
  `perf/README.md` (mục T207; sửa `policy_version=2026-11` cũ thành `2026-12`). Ba chỗ lệch tài liệu ghi vào `aidlc/audit.md`.

## 8. T213 — quickstart §3 bước 1–18 trên môi trường local

Cùng môi trường mục 5. Bước 1–17 chạy bằng script API (tạm, không đưa vào repo) có kiểm từng điều kiện; phần giao diện
của bước 7, 8, 9, 13 có thêm Playwright ở mục 5. Backend được khởi động lại trước script để xóa bộ đếm rate limit của
lượt e2e. Bước 4 chạy sau bước 5 vì cùng bộ đếm IP.

| Bước | Kết quả | Quan sát |
|---|---|---|
| 1 | PASS | register 202; Mailpit 1 email "Xác thực email đăng ký English 1-1"; đăng nhập trước xác thực 403 `EMAIL_NOT_VERIFIED` |
| 2 | PASS | verify 200 `ACTIVE`; bấm lại 410 `TOKEN_INVALID`; gửi lại 202 → link cũ 410, link mới 200 `ACTIVE` |
| 3 | PASS | đăng ký lại email đã ACTIVE 202, thân phản hồi giống hệt bước 1 (rỗng); chủ email nhận "Có người vừa đăng ký bằng email của bạn" |
| 4 | PASS | sau 4 lượt đăng ký từ 127.0.0.1 (bước 1, 2, 3, 5): lượt 5 → 202, lượt 6 → 429 |
| 5 | PASS | người 14 tuổi: email xác thực đến; verify → `AWAITING_GUARDIAN_CONSENT`; đăng nhập 403 `GUARDIAN_CONSENT_PENDING`; giáo vụ có thông báo; ghi đồng ý 200 → `ACTIVE`; email "Tài khoản English 1-1 đã sẵn sàng"; đăng nhập 200 |
| 6 | PASS | `GET /me/student-status` → `{"prospect":true,…}`; 0 ghi danh; `POST /sessions` → 404 (FE chặn bằng `RequireRole`) |
| 7 | PASS | tải mp3 201 (audio/mpeg, 33.360 B); xuất bản bài có lỗi 422 `TEST_INVALID`, issues `CHOICE_NO_CORRECT`, `QUESTION_LEVEL_MISSING`; sửa rồi xuất bản 200, phiên bản [1]. UI: `test-authoring.spec.ts` PASS |
| 8 | PASS | `GET /placement` 200 (20 câu, 30 phút); bắt đầu 201; mở lại `deadlineAt` không đổi; nghe 200, 200, lần 3 → 409; Range 206 `bytes 0-99/33360`; đề không có khóa đáp án. UI: `placement-attempt.spec.ts` PASS (tải lại không đặt lại đồng hồ) |
| 9 | PASS | dời `deadline_at` về quá khứ: mở lại lượt → `AWAITING_GRADING`, `autoSubmitted: true`; Nghe/Đọc/Ngữ pháp `BELOW_A1`, Viết chờ chấm, mức tổng `BELOW_A1`; không có đáp án. Kiểm riêng job: lượt khác dời hạn, không gọi API, job tự nộp lúc 15:00:00 (30 giây sau), `auto_submitted = true` |
| 10 | PASS | giao chấm 204; GV1 thấy trong hàng chờ; chấm 200 → `COMPLETED`; email "Kết quả test thử trình độ của bạn đã hoàn tất" |
| 11 | PASS | làm lại ngay 409 `RETAKE_NOT_YET` (`nextAllowedAt` +30 ngày); giáo vụ cho làm lại 204; bắt đầu lại 201 |
| 12 | PASS | gửi yêu cầu tư vấn 201; giáo vụ thấy sau 52 ms, có thông báo; gửi lần 2 409 `CONSULTATION_OPEN_EXISTS` |
| 13 | PASS | tự ghi danh 201 `PENDING_PAYMENT`, `teacherId` null, `source SELF`, công nợ 3.000.000; ghi danh thêm 409 `SELF_ENROLLMENT_PENDING_EXISTS`; thanh toán khi chưa có GV 409 `ENROLLMENT_TEACHER_REQUIRED`; `PUT /students/{id}/teacher` 200; thanh toán 201 → `ACTIVE`; `prospect: false`; slot 200 (56 khung); đặt buổi 201 |
| 14 | PASS | tự hủy 200 `CANCELLED`; dòng công nợ còn trong `GET /receivables` với `cancelled: true`, không có trong `?hasDebt=true` |
| 15 | PASS | GV1 giao bài Dạy học kèm cho xem đáp án 201; học viên làm 3 câu, nộp 200; GV chấm → `COMPLETED`, `score10` 0 (cố ý chọn sai); trang tiến bộ có dòng bài; đáp án hiện. Giao bài Cả hai kèm cho xem đáp án 422 `REVEAL_NOT_ALLOWED` |
| 16 | PASS | GV2 giao bài cho học viên của GV1 404; xem lượt 404; xem danh sách lần giao 404 |
| 17 | PASS | trước: tự luận 1, nhận xét 1, câu có điểm 40, SĐT 1; ẩn danh hóa 200; sau: tự luận 0, nhận xét 0, câu có điểm 40; tư vấn `phone`/`note` NULL; 2 lượt còn điểm |
| 18 | PASS | `ModularityTests` 3/3 trong `spotless:apply verify` (mục 1) |

## 9. Lệch, rủi ro, việc cần người dùng

1. **T207 chưa đạt ngưỡng** (mục 4): `submit` p95 589 ms ở lần 2, `view` p95 691 ms ở lần 1. Chỉ đo trên laptop.
2. `perf/results/summary.json` (T141, đã commit trước đây) chứa 100 JWT ký bằng secret thử tải công khai, đã hết hạn.
   Nên xóa `setup_data` khỏi tệp đó nếu gitleaks báo.
3. T210 thêm volume `files` vào `docker-compose.prod.yml` và `mkdir/chown /data/files` vào `backend/Dockerfile`. Trước
   đó bản prod không có volume cho tệp tải lên, tệp mất khi tạo lại container. Bản VPS đang chạy (nếu có) cần
   `docker compose up -d --build` để có volume; tệp cũ trong container không tự chuyển sang.
4. Bước 14 của quickstart: dòng công nợ của ghi danh đã hủy vẫn trả về trong `GET /receivables` (đánh dấu `cancelled`)
   và chỉ bị loại khi lọc `hasDebt=true`; báo cáo không đo tổng công nợ trên giao diện.
