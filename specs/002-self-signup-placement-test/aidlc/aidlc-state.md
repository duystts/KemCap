# AI-DLC State — Tự đăng ký, test thử trình độ và công cụ soạn bài kiểm tra

- **Feature dir**: specs/002-self-signup-placement-test
- **Profile**: classic
- **Workspace**: brownfield (mở rộng feature 001: backend/, frontend/)
- **Created**: 2026-11-19
- **Current stage**: Construction — B2 (U2, U3, U4 song song)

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
| U2 (B2) | [x] | [x] | [ ] | |
| U3 (B2) | [x] | [x] | [x] | PASS_WITH_NOTES |
| U4 (B2) | [x] | [x] | [x] | PASS_WITH_NOTES (T105, T106 mở) |
| U5 (B3) | [x] | [ ] | [ ] | |
| U6 (B3) | [x] | [ ] | [ ] | |
| U7 (B3) | [ ] | [ ] | [ ] | |
| U8 (B4) | [ ] | [ ] | [ ] | |

### Construction (once)
- [ ] 3.6 Build & Test toàn bộ (`verify --all`)
- [ ] Converge (`/speckit-converge`)

## Next step

B2: U2, U3, U4 song song trên worktree; sau đó verify từng unit
