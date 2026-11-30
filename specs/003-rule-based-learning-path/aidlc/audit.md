# AI-DLC Audit — Sinh bản nháp lộ trình học theo luật từ kết quả test đầu vào

Append-only. Mỗi lệnh `speckit.aidlc.*` thêm một mục; KHÔNG sửa/xóa mục cũ.

| Thời gian (UTC) | Stage | Lệnh | Sự kiện | Quyết định / Người duyệt | Artifact |
|-----------------|-------|------|---------|--------------------------|----------|
| 2026-11-30T09:00Z | 2.3 | speckit.specify | approved | Spec 003 tạo theo yêu cầu "impl các feature" của người dùng; A-1…A-8 Claude chốt mặc định, chờ người dùng review. Nhánh feat/003-rule-based-learning-path tách từ feat/002 | spec.md, checklists/requirements.md |
| 2026-11-30T09:05Z | 0.x | speckit.aidlc.init | approved | Profile classic, brownfield. Tự duyệt theo ủy quyền 2026-11-19 (áp tương tự cho 003) | aidlc/aidlc-state.md, aidlc/audit.md |
| 2026-11-30T09:40Z | 2.4 | speckit.aidlc.stories | approved | Tự duyệt theo ủy quyền: 3 persona, 15 story; gaps FR-P18/SC-P01/SC-P03 để plan/test; M-1…M-7 chốt theo khuyến nghị, ghi spec Clarifications Session 2026-11-30 | aidlc/stories.md, spec.md |
| 2026-11-30T09:55Z | 2.1 | speckit.aidlc.reverse | approved | Tự duyệt theo ủy quyền. OQ-1/OQ-2 trùng M-1; OQ-3,4,6,7,8,9 chốt trong spec Clarifications (OQ-7 sửa A-6: dùng thông báo sẵn có kèm email); OQ-5 (created_by bản nháp) để plan | aidlc/reverse-engineering.md, spec.md |
| 2026-11-30T10:30Z | 2.6/2.8 | speckit.plan | approved | Tự duyệt theo ủy quyền. Constitution Check PASS (ghi chú: sửa schema learning_path cần leader review ở PR). DRAFT trong learning_path; created_by nullable (OQ-5) | plan.md, research.md, data-model.md, contracts/rest-api.md, quickstart.md |
| 2026-11-30T10:55Z | 3.2/3.3 | speckit.aidlc.nfr | approved | Tự duyệt theo ủy quyền: 23 NFR (tham chiếu 7 NFR 002). Đề xuất P-1 (sinh chen nhau), P-2 (QueryCountIT), P-3 (404/409 FE), P-4 (múi giờ), P-5 (stories A-6) đều chấp nhận, đã áp | aidlc/nfr.md, research.md, contracts/rest-api.md, aidlc/stories.md |
| 2026-11-30T10:56Z | 2.7/2.9 | speckit.aidlc.units | approved | Tự duyệt: 5 unit, DAG U1→U2→U3→U5; U1→U4→U5; U5 owner Claude (developer agent) | aidlc/unit-of-work.md, aidlc/aidlc-state.md |
| 2026-12-01T00:10Z | Tasks | speckit.tasks + speckit.aidlc.map-tasks | approved | 48 task (T001–T048), test bộ sinh viết trước, P-2 = T024; map không có task mơ hồ/vi phạm bolt | tasks.md, aidlc/task-map.md |
| 2026-12-01T00:15Z | 3.5 U1 | speckit.aidlc.unit-gate | approved | Tự duyệt theo ủy quyền. Phạm vi T001–T016; DoD: FoundationIT xanh, DiagnosisTest/ModularityTests xanh, FE lint/test/build sạch | tasks.md, aidlc/unit-of-work.md |
| 2026-12-01T03:30Z | 3.6 U1 | speckit.aidlc.verify | approved | PASS_WITH_NOTES, tự duyệt theo ủy quyền. mvnw verify 427 unit + 363 IT, spotless, FE lint/vitest 362/build xanh. 3 test notification 001 T149 (viết trước, chưa có code) cất vào stash@{0} để build chạy được | aidlc/build-test-U1.md, aidlc/review-U1.md |
