# Task → Unit map — 003

Nguồn: `tasks.md` (mỗi task ghi `(U#)` cuối dòng), `aidlc/unit-of-work.md`. Bolt: B1 = U1 · B2 = U2 ‖ U4 · B3 = U3 · B4 = U5.

| Unit | Task IDs | Count | Done |
|------|----------|-------|------|
| U1 | T001, T002, T003, T004, T005, T006, T007, T008, T009, T010, T011, T012, T013, T014, T015, T016 | 16 | 0 |
| U2 | T017, T018, T019, T020, T021, T022, T023, T024, T025, T026 | 10 | 0 |
| U4 | T033, T034, T035, T036, T037, T038, T039, T043 | 8 | 0 |
| U3 | T027, T028, T029, T030, T031, T032, T040, T041, T042, T044 | 10 | 0 |
| U5 | T045, T046, T047, T048 | 4 | 0 |

## Kiểm tra

- 48 task, mỗi ID xuất hiện đúng một lần.
- Phụ thuộc: T043 (U4, B2) dùng endpoint sinh lại/bỏ của U3 (B3) — chỉ phụ thuộc hợp đồng, chạy được trên MSW (T016), nên không vi phạm thứ tự bolt. T044 (ma trận quyền) thuộc U3 vì chạm endpoint U3.
- Needs decision: không có.
