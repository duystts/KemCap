# Thử tải (T141)

Kiểm NFR-PERF-01, NFR-PERF-02, NFR-SCAL-01 và NFR-SCAL-03 trên dữ liệu 1.000 học viên, 50 giáo viên. Stack chạy
riêng dưới project `perf`, không đụng CSDL dev.

Chạy từ thư mục `perf/`:

```bash
docker compose -f docker-compose.perf.yml up -d --build --wait postgres mailpit backend
docker compose -f docker-compose.perf.yml exec -T postgres \
  psql -U app -d english -v ON_ERROR_STOP=1 -v policy_version=2026-12 < seed.sql
docker compose -f docker-compose.perf.yml --profile run run --rm k6
docker compose -f docker-compose.perf.yml down -v
```

Chạy k6 ngay sau khi seed: các phòng mở nằm trong khoảng từ 5 phút trước giờ học tới 15 phút sau khi kết thúc.
Bài chạy kéo dài khoảng 14 phút. k6 thoát với mã khác 0 nếu vi phạm ngưỡng; kết quả nằm ở `results/summary.json`.

| Kịch bản | Tải | Ngưỡng |
|---|---|---|
| `booking` | 20 người dùng ảo, 3 phút: xem slot 30 ngày rồi đặt buổi | p95 < 500 ms, p99 < 1 s, không lỗi 5xx |
| `join` | 400 lượt vào phòng trong 60 giây | như trên |
| `read` | 200 người dùng ảo trong 10 phút: lịch, thông báo, phiếu hoặc bài tập | như trên |

`join` và `read` chạy cùng lúc, sau `booking`. 50 giáo viên chỉ có 50 buổi cùng giờ, nên 400 lượt `join` lặp lại trên
100 người tham gia chứ không phải 200 buổi riêng. Lượt đăng nhập không tính vào ngưỡng vì bcrypt chậm có chủ đích.

## Kết quả 2026-11-05

Máy: laptop Windows 8 GB RAM, Docker Desktop; k6 chạy cùng máy với backend. Video dùng adapter `fake`, email qua
Mailpit, không qua Caddy. Backend `mem_limit: 1g`.

| Yêu cầu | p95 | p99 | Lỗi |
|---|---|---|---|
| `GET /enrollments/{id}/slots` (30 ngày), 1.760 lượt | 25,8 ms | 346,9 ms | 0 |
| `POST /sessions`, 1.760 lượt, 0 lượt 409 | 47,1 ms | 197,2 ms | 0 |
| API đọc với 200 người dùng ảo, 61.563 lượt | 6,4 ms | 9,7 ms | 0 |
| `POST /sessions/{id}/join`, chạy cùng `read`, 400 lượt | 15,9 ms | 570,6 ms | 0 |
| `POST /sessions/{id}/join`, chạy riêng, 401 lượt qua đủ 50 buổi | 27,6 ms | 31,2 ms | 0 |

Container backend: bộ nhớ cao nhất 558 MiB trên 1 GiB, 0 lần OOM, 0 lần khởi động lại, không tăng dần trong 10 phút
đo. Không cần thêm index.

Giới hạn của kết quả:

- Lượt `join` chạy cùng `read` chỉ rơi vào 4 buổi do lỗi rải phòng của kịch bản khi đó. Sau khi sửa, `join` chỉ được
  đo lại riêng, chưa đo lại cùng `read`.
- Bộ nhớ đo ở mức container, không đo heap sau GC.
- 50 giáo viên chỉ có 50 buổi cùng giờ, không phải 200 buổi. SC-010 còn phụ thuộc gói LiveKit (research.md R14),
  bài này không kiểm phần đó.

# Thử tải làm test đầu vào (T207, feature 002)

Kiểm NFR-PERF-01, 02, 04 của 002 trên bài test đầu vào 60 câu (40 câu một đáp án, 10 câu nhiều đáp án, 2 nhóm
nghe × 2 câu, 2 nhóm đọc × 2 câu, 2 câu tự luận) và 300 học viên ảo chưa làm test (`seed-placement.sql`,
độc lập với `seed.sql`). Seed đặt bài này làm test công khai.

```bash
docker compose -f docker-compose.perf.yml up -d --build --wait postgres mailpit backend
docker compose -f docker-compose.perf.yml exec -T postgres   psql -U app -d english -v ON_ERROR_STOP=1 -v policy_version=2026-12 < seed-placement.sql
docker compose -f docker-compose.perf.yml --profile run run --rm   -e SUMMARY=/perf/results/placement-<ngày>-summary.json k6 run /perf/placement-attempt.js
docker compose -f docker-compose.perf.yml down -v
```

Chạy từ Git Bash trên Windows: đặt `MSYS_NO_PATHCONV=1` trước lệnh `run` có đường dẫn `/perf/...`, nếu không Git Bash
đổi đường dẫn thành `C:/Program Files/Git/perf/...` và k6 thoát với mã 255 (hoặc chạy từ PowerShell).

Mỗi học viên chỉ làm test đầu vào một lần trong 30 ngày, nên chạy lại phải `down -v` rồi seed lại. `policy_version`
phải bằng `app.privacy.policy-version` của backend (mặc định `2026-12`). Stack thử tải nâng giới hạn đăng nhập theo
IP (`APP_RATELIMIT_LOGINPERIP15M`) vì k6 đăng nhập 170 học viên từ một IP; giới hạn thật vẫn là 30 lần/15 phút.
Tệp kết quả không chứa token (`handleSummary` bỏ `setup_data`).

| Kịch bản | Tải | Ngưỡng |
|---|---|---|
| `taking` | 50 người dùng ảo vào dần trong 30 giây (`RAMP`), mỗi người: bắt đầu lượt, xem đề, lưu 1 câu/giây trong 5 phút, cứ 60 lần lưu thì xem lại đề | `save` p95 < 200 ms, `view` p95 < 500 ms |
| `submitting` | từ giây 30: 20 người dùng ảo × 5 lượt, mỗi lượt một học viên mới: bắt đầu, xem đề, lưu đủ 60 câu (cách 0,1 giây), nộp | `submit` p95 < 500 ms, p99 < 1 s |
| chung | | `start` p95 < 500 ms; 0 lỗi 5xx; 0 mã ngoài dự kiến |

Biến môi trường: `TAKERS` (50), `SUBMITTERS` (20), `SUBMITS_PER_VU` (5), `DURATION` (`5m`), `RAMP` (`30s`), `SUMMARY`.

## Kết quả 2026-11-29

Máy: laptop Windows, Docker Desktop; k6, backend (`mem_limit: 1g`) và PostgreSQL cùng một máy, không qua Caddy.
Tệp: `results/placement-2026-11-29-run{1,2}.txt`, `-summary.json`, `-docker-stats.txt`.

| Yêu cầu | Lần 1 (50 VU vào cùng lúc) p95 / p99 | Lần 2 (vào dần 30 giây) p95 / p99 | Ngưỡng |
|---|---|---|---|
| `PUT /attempts/{id}/answers/{qid}` (`save`) | 24,3 / 44,5 ms (20.700 lượt) | 22,3 / 36,9 ms (21.492 lượt) | p95 < 200 ms — **đạt** |
| `GET /attempts/{id}` (`view`) | **691,5** / 934,8 ms (350 lượt) | 83,3 / 136,9 ms (393 lượt) | p95 < 500 ms |
| `POST /attempts/{id}/submit` (`submit`) | 494,4 / 536,1 ms (100 lượt) | **589,3** / 617,8 ms (100 lượt) | p95 < 500, p99 < 1000 ms |
| `POST /placement/attempts` (`start`) | **1.320** / 1.560 ms (150 lượt) | 162,8 / 251,4 ms (150 lượt) | p95 < 500 ms (ngưỡng phụ) |
| Lỗi 5xx / mã ngoài dự kiến | 0 / 0 (21.470 request) | 0 / 0 (22.305 request) | 0 |

Backend: bộ nhớ container cao nhất 626 MiB (lần 1) và 537 MiB (lần 2) trên 1 GiB, CPU cao nhất khoảng 310 %.

Nhận xét:

- **Không lần nào đạt đủ mọi ngưỡng.** Lần 1 trượt `view` (và `start`) khi 50 người dùng ảo bắt đầu cùng một lúc
  trên JVM vừa khởi động. Lần 2 cho người dùng vào dần trong 30 giây thì `view` và `start` đạt nhưng `submit` p95
  = 589 ms, vượt 500 ms (p99 vẫn dưới 1 s).
- Nộp bài một mình trên backend đã chạy nóng: `submit` p95 35 ms, `view` 11 ms, `save` 20 ms (5 lượt nộp liên tiếp).
  Nhiều khả năng đuôi chậm của `submit` là do 20 người dùng ảo bắt đầu cùng lúc, làm cùng nhịp nên nộp gần như đồng
  thời và các lượt nộp phải xếp hàng (mỗi lượt chấm 60 câu và chẩn đoán trong một giao dịch). Chưa đo để xác nhận.
- Số đo trên laptop, k6 chạy chung máy với backend và PostgreSQL, nên chỉ để tham khảo. Cần đo lại trên VPS (T241)
  trước khi kết luận NFR-PERF-04.
