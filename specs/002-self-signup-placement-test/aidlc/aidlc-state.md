# AI-DLC State — Tự đăng ký, test thử trình độ và công cụ soạn bài kiểm tra

- **Feature dir**: specs/002-self-signup-placement-test
- **Profile**: classic
- **Workspace**: brownfield (mở rộng feature 001: backend/, frontend/)
- **Created**: 2026-11-19
- **Current stage**: Construction — code xong (U1–U11, Polish, Converge); còn U12 deploy + phiên thử (chờ VPS); hạn báo cáo 2026-12-10

## Stage progress

Ký hiệu: `[ ]` chưa làm · `[~]` đang chờ duyệt · `[x]` đã duyệt · `[-]` bỏ qua theo profile

### Inception
- [x] 2.1 Reverse Engineering (`reverse`) — chỉ brownfield
- [x] 2.3 Requirements Analysis (`/speckit-specify` + `/speckit-clarify`)
- [x] 2.4 User Stories (`stories`)
- [x] 2.6/2.8 Domain & Contract Design (`/speckit-plan`)
- [x] 3.2/3.3 NFR Requirements & Design (`nfr`)
- [x] 2.7/2.9 Units Generation & Delivery Planning (`units`)
- [x] Tasks + task→unit map (`/speckit-tasks` + `map-tasks`)

### Construction (per unit)

| Unit | Plan approved | Implemented | Verified | Verdict |
|------|---------------|-------------|----------|---------|
| U1 (B1) | [x] | [x] | [x] | PASS_WITH_NOTES |
| U2 (B2) | [x] | [x] | [x] 2026-11-29 (qua verify --all) | FAIL (F1) ban đầu → F1 sửa ở U10 (T215, T219), kiểm lại trong 3.6 build-test-002-all.md; 2026-12-08 BE/FE chạy lại toàn bộ xanh (003 build-test-all.md) |
| U3 (B2) | [x] | [x] | [x] | PASS_WITH_NOTES |
| U4 (B2) | [x] | [x] | [x] | PASS_WITH_NOTES (T105, T106 mở) |
| U5 (B3b) | [x] | [x] 2026-11-26 | [x] 2026-11-27 | PASS_WITH_NOTES (review-B3b.md: F1–F11 sửa, F12–F13 ghi rủi ro); BE 399 unit + 306 IT xanh |
| U6 (B3b) | [x] | [x] 2026-11-26 | [x] 2026-11-27 | PASS_WITH_NOTES (review-B3b.md); T147 xong; FE 301/301, lint/prettier/build sạch |
| U7 (B4) | [x] 2026-11-25 | [x] 2026-11-27 | [x] 2026-11-29 | PASS_WITH_NOTES (review-U7.md: F1–F12 sửa) |
| U8 (B5) | [x] 2026-11-25 | [x] 2026-11-27 | [x] 2026-11-29 | PASS_WITH_NOTES (review-U8.md: F1 chặn đã sửa, F2–F7 sửa, F8 chấp nhận, F9 backlog); BE 418 unit + 350 IT, FE 345/345 |
| U9 (B3a) | [x] 2026-11-25 | [x] 2026-11-25 | [x] 2026-11-25 | PASS_WITH_NOTES (review-B3a.md) |
| U10 (B3a) | [x] 2026-11-25 | [x] 2026-11-25 | [x] 2026-11-25 | PASS_WITH_NOTES (review-B3a.md) — T243 xong (gộp thông báo) |
| U11 (B3a) | [x] 2026-11-25 | [x] 2026-11-25 | [x] 2026-11-25 | PASS_WITH_NOTES (review-B3a.md) |
| U12 (B3a/B3b) | [x] 2026-11-25 | [~] T238 xong; T240–T242 chờ VPS | [ ] | |

### Construction (once)
- [x] 3.6 Build & Test toàn bộ (`verify --all`) — 2026-11-29 T212/T213, build-test-002-all.md
- [x] Converge (`/speckit-converge`) — 2026-11-29, Phase 11 T244–T255 xong (38fc489)

## Next step

2026-11-30: code 002 xong (U1–U11, Polish, Converge). Còn U12: T240 deploy (người dùng thuê VPS + Brevo/R2), T241 đo tải trên VPS (gồm đo lại T207), T242 + T106 phiên thử với nhóm. Push nhánh + PR vào main do người dùng quyết.
