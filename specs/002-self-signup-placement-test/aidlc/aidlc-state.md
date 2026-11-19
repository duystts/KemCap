# AI-DLC State — Tự đăng ký, test thử trình độ và công cụ soạn bài kiểm tra

- **Feature dir**: specs/002-self-signup-placement-test
- **Profile**: classic
- **Workspace**: brownfield (mở rộng feature 001: backend/, frontend/)
- **Created**: 2026-11-19
- **Current stage**: 3.2/3.3 NFR

## Stage progress

Ký hiệu: `[ ]` chưa làm · `[~]` đang chờ duyệt · `[x]` đã duyệt · `[-]` bỏ qua theo profile

### Inception
- [x] 2.1 Reverse Engineering (`reverse`) — chỉ brownfield
- [x] 2.3 Requirements Analysis (`/speckit-specify` + `/speckit-clarify`)
- [x] 2.4 User Stories (`stories`)
- [x] 2.6/2.8 Domain & Contract Design (`/speckit-plan`)
- [ ] 3.2/3.3 NFR Requirements & Design (`nfr`)
- [ ] 2.7/2.9 Units Generation & Delivery Planning (`units`)
- [ ] Tasks + task→unit map (`/speckit-tasks` + `map-tasks`)

### Construction (per unit)

| Unit | Plan approved | Implemented | Verified | Verdict |
|------|---------------|-------------|----------|---------|
| _(điền sau khi chạy units)_ | | | | |

### Construction (once)
- [ ] 3.6 Build & Test toàn bộ (`verify --all`)
- [ ] Converge (`/speckit-converge`)

## Next step

Chạy `/speckit-aidlc-reverse` → `/speckit-aidlc-stories` → `/speckit-plan`
