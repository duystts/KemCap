# AI-DLC State — Sinh bản nháp lộ trình học theo luật từ kết quả test đầu vào

- **Feature dir**: specs/003-rule-based-learning-path
- **Profile**: classic
- **Workspace**: brownfield (mở rộng feature 001 lộ trình + 002 chẩn đoán: backend/, frontend/)
- **Created**: 2026-11-30
- **Current stage**: Construction xong, verify --all PASS_WITH_NOTES (2026-12-08); đã merge vào main
- **Hạn**: báo cáo cuối 2026-12-10

## Stage progress

Ký hiệu: `[ ]` chưa làm · `[~]` đang chờ duyệt · `[x]` đã duyệt · `[-]` bỏ qua theo profile

### Inception
- [x] 2.1 Reverse Engineering (`reverse`) — chỉ brownfield; bản ngắn cho phần lộ trình + chẩn đoán, phần còn lại dùng `specs/002-self-signup-placement-test/aidlc/reverse-engineering.md`
- [x] 2.3 Requirements Analysis (`/speckit-specify` + `/speckit-clarify`)
- [x] 2.4 User Stories (`stories`) — 3 persona, 15 story; M-1…M-7 chốt theo khuyến nghị (spec Clarifications)
- [x] 2.6/2.8 Domain & Contract Design (`/speckit-plan`) — DRAFT trong learning_path, bộ sinh thuần, R-01…R-11
- [x] 3.2/3.3 NFR Requirements & Design (`nfr`) — 23 NFR; P-1…P-5 áp vào research/contracts/stories
- [x] 2.7/2.9 Units Generation & Delivery Planning (`units`) — 5 unit, B1=U1 · B2=U2‖U4 · B3=U3 · B4=U5
- [x] Tasks + task→unit map (`/speckit-tasks` + `map-tasks`) — 48 task

### Construction (per unit)

| Unit | Plan approved | Implemented | Verified | Verdict |
|------|---------------|-------------|----------|---------|
| U1 (B1) nền BE + skeleton | [x] 2026-12-01 | [x] 2026-12-01 | [x] 2026-12-01 | PASS_WITH_NOTES (review-U1 F1–F2 sửa tài liệu; F3–F5 sửa ở U2; F6–F10 info); BE 427 unit + 363 IT xanh |
| U2 (B2) bộ sinh + tự sinh | [x] 2026-12-01 | [x] 2026-12-01 | [x] 2026-12-01 | PASS_WITH_NOTES (review-U2 F1–F5, F7 chuyển sang U3); BE 454 unit + 369 IT xanh |
| U4 (B2) FE nháp | [x] 2026-12-01 | [x] 2026-12-01 | [x] 2026-12-01 | PASS_WITH_NOTES (review-U4 F1–F6 đã sửa); FE 383/384 (1 timeout AttemptPage 002, chạy riêng xanh) |
| U3 (B3) API nháp | [x] 2026-12-01 | [x] 2026-12-01 | [x] 2026-12-08 (verify --all) | PASS_WITH_NOTES (review R3 sửa: IT ẩn danh; R7 info); BE 484 unit + 387 IT xanh |
| U5 (B4) tích hợp + kiểm chứng | [x] 2026-12-01 | [x] 2026-12-01 | [x] 2026-12-08 (verify --all) | PASS_WITH_NOTES (R6 sửa câu thông báo; R2 đo tay để lại); Playwright 2/2, vitest 469/469; T047 k6 trượt trên laptop → đo trên VPS |

### Construction (once)
- [x] 3.6 Build & Test toàn bộ (`verify --all`) — 2026-12-08 PASS_WITH_NOTES, `aidlc/build-test-all.md`; T047 chuyển đo trên VPS cùng T241
- [x] Converge (`/speckit-converge`) — 2026-12-09: converged, 18 FR + SC-P01–P05 + edge case đối chiếu code, 0 finding; tasks.md không thêm phase

## Next step

Feature 003 đã merge vào `main`. Còn: T047 k6 trên bản deploy VPS (devops, cùng T241 của 002); đo tay SC-P03 (R2) cùng phiên thử T242.
