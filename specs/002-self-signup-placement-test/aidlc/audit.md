# AI-DLC Audit — Tự đăng ký, test thử trình độ và công cụ soạn bài kiểm tra

Append-only. Mỗi lệnh `speckit.aidlc.*` thêm một mục; KHÔNG sửa/xóa mục cũ.

| Thời gian (UTC) | Stage | Lệnh | Sự kiện | Quyết định / Người duyệt | Artifact |
|-----------------|-------|------|---------|--------------------------|----------|
| 2026-11-19T16:30Z | 2.3 | speckit.specify | approved | Spec 002 viết xong; FR-S04 chốt phương án A (người dùng, "ok a") | spec.md, checklists/requirements.md |
| 2026-11-19T16:30Z | 0.x | speckit.aidlc.init | started | Workspace brownfield | aidlc/aidlc-state.md |
| 2026-11-19T16:30Z | 0.x | speckit.aidlc.init | gate-shown | Đề xuất profile classic | aidlc/aidlc-state.md |
| 2026-11-19T16:31Z | 0.x | speckit.aidlc.init | approved | Profile classic — người dùng ("duyet") | aidlc/aidlc-state.md |
| 2026-11-19T16:31Z | 2.1 | speckit.aidlc.reverse | started | Giao aidlc-architect | aidlc/reverse-engineering.md |
| 2026-11-19T16:34Z | — | (ủy quyền) | approved | Người dùng ủy quyền tự duyệt mọi gate plan + agent tự implement các unit đã duyệt; review sau; không push/PR | aidlc/aidlc-state.md |
| 2026-11-19T16:37Z | 2.1 | speckit.aidlc.reverse | gate-shown | 12 phát hiện, 11 câu hỏi mở | aidlc/reverse-engineering.md |
| 2026-11-19T16:37Z | 2.1 | speckit.aidlc.reverse | approved | Tự duyệt theo ủy quyền 2026-11-19. Plan phải xử lý: mô hình UserStatus, DispatchService chặn email <16t, enrollment teacher_id NOT NULL, proficiency đè kết quả chính thức, port lưu trữ tệp + rate limit mới, đặt bài kiểm tra trong module learning (không thêm module để khỏi sửa constitution) | aidlc/reverse-engineering.md |
| 2026-11-19T16:37Z | 2.4 | speckit.aidlc.stories | started | Giao aidlc-product | aidlc/stories.md |
| 2026-11-19T16:44Z | 2.4 | speckit.aidlc.stories | gate-shown | 5 persona, 47 story, 21 mâu thuẫn spec (M-1..M-21) | aidlc/stories.md |
| 2026-11-19T16:44Z | 2.4 | speckit.aidlc.stories | approved | Tự duyệt theo ủy quyền 2026-11-19; M-1..M-21 chốt theo khuyến nghị, ghi vào spec Clarifications "Session 2026-11-19 (bước stories)" chờ người dùng review | aidlc/stories.md, spec.md |
| 2026-11-19T16:44Z | 2.6/2.8 | speckit.plan | started | research.md, data-model.md, contracts/ | plan.md |
| 2026-11-19T16:46Z | 2.6/2.8 | speckit.plan | approved | Tự duyệt theo ủy quyền 2026-11-19; Constitution Check PASS; không thêm module; prospect tính ở catalog để tránh vòng | plan.md, research.md, data-model.md, contracts/, quickstart.md |
| 2026-11-19T16:46Z | 3.2/3.3 | speckit.aidlc.nfr | started | Giao aidlc-architect | aidlc/nfr.md |
| 2026-11-19T16:46Z | 2.7/2.9 | speckit.aidlc.units | started | Giao aidlc-architect (sau nfr) | aidlc/unit-of-work.md |
| 2026-11-19T16:56Z | 3.2/3.3 | speckit.aidlc.nfr | approved | Tự duyệt theo ủy quyền 2026-11-19; 48 NFR; P-1..P-10 đưa vào research R-05/R-11/R-12/R-18, data-model, contracts, plan; thêm rate limit login | aidlc/nfr.md |
| 2026-11-19T16:56Z | 2.7/2.9 | speckit.aidlc.units | approved | Tự duyệt theo ủy quyền 2026-11-19; 8 unit, 4 bolt (B1 U1; B2 U2,U3,U4; B3 U5,U6,U7; B4 U8), DAG không vòng | aidlc/unit-of-work.md |
| 2026-11-19T17:08Z | Tasks | speckit.tasks | approved | Tự duyệt theo ủy quyền; 213 task (~82 test); sửa 3 chỗ lệch: CHECK enrollment cho CANCELLED, NOT_FOUND thay FILE_NOT_FOUND, SEC-12 theo R-18 (LRU) | tasks.md, data-model.md, aidlc/nfr.md |
| 2026-11-19T17:08Z | Tasks | speckit.aidlc.map-tasks | approved | Mọi task có đúng một unit; không task cần quyết; Polish gắn U8 | aidlc/task-map.md |
| 2026-11-19T17:08Z | Construction U1 | speckit.aidlc.unit-gate | approved | Tự duyệt theo ủy quyền; scope T001–T030; giao aidlc-developer | tasks.md |
| 2026-11-19T17:37Z | Construction U1 | speckit.implement | approved | aidlc-developer xong T001–T030; commit 7889fb2, f18820f; báo verify xanh (164 unit, 190 IT; FE 141 test) | tasks.md |
| 2026-11-19T17:46Z | Construction U1 | speckit.aidlc.verify | approved | PASS_WITH_NOTES, tự duyệt theo ủy quyền. 0 BLOCKING, 8 NON-BLOCKING; F1 chốt R-19 (fetch blob); F2,F4 giao U2; F3,F6,F7 giao U3; F8 giao U7; F5 ghi rủi ro R-19 | aidlc/build-test-U1.md, research.md |
| 2026-11-19T17:46Z | Construction B2 | speckit.aidlc.unit-gate | approved | Tự duyệt U2 (T031–T065), U3 (T066–T088), U4 (T089–T106); chạy song song trên worktree | tasks.md |
| 2026-11-19T18:50Z | Construction U3/U4 | speckit.aidlc.verify | changed | U3 review PASS_WITH_NOTES: sửa F1 (placement chỉ bài LIBRARY), F3, F5, F6; F2 sửa contract; F4 ghi chú cho U5. U4 review PASS_WITH_NOTES: sửa F1-F3, F6, F7, F10. Giao lại developer, verify lại sau khi sửa | aidlc/build-test-U3.md, aidlc/build-test-U4.md, contracts/rest-api.md |
| 2026-11-19T18:52Z | Construction U4 | speckit.aidlc.verify | approved | PASS_WITH_NOTES sau sửa F1-F3,F4,F6,F7,F10 (ed08dda, FE 194/194); còn F5,F8,F9,F11-F14 nhỏ; T105 (nối API thật) làm khi verify --all, T106 (phiên thử với người) chờ người dùng. Tự duyệt theo ủy quyền | aidlc/build-test-U4.md |
| 2026-11-19T18:52Z | Construction U6 | speckit.aidlc.unit-gate | approved | Tự duyệt; scope T133–T147; phụ thuộc U4 đã Verified | tasks.md |
| 2026-11-19T19:13Z | Construction U3 | speckit.aidlc.verify | approved | PASS_WITH_NOTES sau sửa F1,F3,F5,F6 (e1ab523); verify lại trên nhánh feature: 287 unit, 217 IT xanh; F4 (vòng package nội bộ learning) chuyển U5. Tự duyệt | aidlc/build-test-U3.md |
| 2026-11-19T19:13Z | Construction U2 | speckit.implement | approved | 51edfb7 merge không xung đột; developer báo 171 unit, 228 IT, FE 161 xanh | tasks.md |
| 2026-11-19T19:13Z | Construction U5 | speckit.aidlc.unit-gate | approved | Tự duyệt; scope T107–T132; phụ thuộc U3 Verified | tasks.md |
