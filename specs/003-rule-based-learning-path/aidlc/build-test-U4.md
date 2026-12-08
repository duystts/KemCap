# Build & Test Report — U4 — 003 Lộ trình theo luật từ test đầu vào

- **Ngày (UTC)**: 2026-11-30 (frontend chạy khoảng 18:39–18:45 UTC, sau khi maven của U2 đã xong; giờ VN 2026-12-01)
- **Unit**: U4 (FE bản nháp lộ trình: `LearningPathEditor` tách `onSave`/`askReason`, `PathDraftPanel`, `DiagnosisSummary`, `ArchivedPaths`, dòng nguồn trong `LearningPathView`, nhãn "Có lộ trình chờ duyệt"; chạy trên MSW)
- **Tasks trong phạm vi**: T033–T039, T043. Hoàn thành 8/8 (cả 8 đều đánh `[x]` trong `tasks.md`)
- **Môi trường**: Windows 11, nhánh `feat/003-rule-based-learning-path`, chưa commit. Các lệnh chạy tuần tự, không có tiến trình java/maven nào chạy cùng lúc (đã kiểm `tasklist` trước khi chạy).

## 1. Build

| Thành phần | Lệnh | Kết quả | Ghi chú |
|------------|------|---------|---------|
| Frontend lint | `cd frontend && npm run lint` (`oxlint src`) | PASS (exit 0): 0 lỗi, 17 cảnh báo | Cả 17 cảnh báo nằm ở file ngoài U4 (`react(purity)`, `set-state-in-effect`, `only-export-components`). Đây là cùng nhóm cảnh báo đã có ở U1 |
| Frontend format | `npx prettier --check` trên 14 file U4 (7 file sửa và 7 file mới trong `git status` dưới `frontend/src`, xem danh sách dưới bảng) | PASS: "All matched files use Prettier code style!" | |
| Frontend build | `cd frontend && npm run build` (`tsc -b && vite build`) | PASS (exit 0), "✓ 2818 modules transformed", "built in 3.66s" | Cảnh báo có sẵn từ trước: một số chunk lớn hơn 500 kB |

Danh sách file đã kiểm prettier:
- Sửa: `catalog/profiles/{StudentProfilePage.tsx, StudentProfilePage.test.tsx, StudentsListPage.tsx}`, `learning/path/{LearningPathEditor.tsx, LearningPathEditor.test.tsx, LearningPathView.tsx}`, `mocks/handlers/learning.ts`
- Mới: `catalog/profiles/StudentsListPage.test.tsx`, `learning/path/{ArchivedPaths.tsx, vnDate.ts}`, `learning/path/draft/{DiagnosisSummary.tsx, PathDraftPanel.tsx, PathDraftPanel.test.tsx, draftState.ts}`

## 2. Test

| Bộ test | Lệnh | Pass / Fail / Skip | Ghi chú |
|---------|------|--------------------|---------|
| Frontend unit (vitest), toàn bộ, lần 1 | `cd frontend && npx vitest run` | 383 / 1 / 0 (59 file: 58 qua, 1 lỗi), exit 1, Duration 168.53s | Ca lỗi duy nhất: `src/features/tests/taking/AttemptPage.test.tsx > AttemptPage > hiện đồng hồ, lưới số câu, câu đã lưu khi tải lại; trả lời thì lưu và báo "Đã lưu"`, báo `Error: Test timed out in 5000ms.` Đây là file của 002, không thuộc U4. Lần này maven không chạy cùng lúc |
| Chạy lại file bị timeout | `npx vitest run src/features/tests/taking/AttemptPage.test.tsx` | 11 / 0 / 0 (1/1 file), exit 0 | Chạy riêng thì xanh. Lỗi ở lần 1 là timeout khi chạy cả bộ, không phải hồi quy |
| Test U4 (T033, T036–T039, T043) | `npx vitest run src/features/learning/path src/features/catalog/profiles/StudentProfilePage.test.tsx src/features/catalog/profiles/StudentsListPage.test.tsx` | 32 / 0 / 0 (4/4 file), exit 0 | Số ca theo file: `PathDraftPanel.test.tsx` 17, `StudentProfilePage.test.tsx` 10, `LearningPathEditor.test.tsx` 4 (3 ca của 001 + 1 ca `onSave`/`askReason=false`), `StudentsListPage.test.tsx` 1. Ở lần chạy toàn bộ, 4 file này cũng xanh |
| Nối API thật / e2e Playwright | — | NOT RUN | U4 chạy trên MSW theo thiết kế. Nối API thật và e2e thuộc U5 (B4) |

## 3. Review độc lập (theo constitution)

| Nguyên tắc | Kết quả (Đạt / Vi phạm / N/A) | Bằng chứng (file:dòng) |
|------------|-------------------------------|------------------------|
| I. Modular Monolith | N/A | Chỉ có thay đổi FE |
| II. Provider-Agnostic | N/A | Không có dịch vụ ngoài, không thêm phụ thuộc npm |
| III. Free-First & YAGNI | Đạt | Không thêm thư viện hay hạ tầng. Ghi chú của review-U4 F2/F8 (`ConfirmDialog` cục bộ trùng chức năng, prop chỉ được test dùng) vẫn còn hiệu lực |
| IV. Kiểm thử nghiệp vụ trọng yếu | Đạt | Vitest U4 32/0/0. Ca phân quyền phía FE (học viên không render panel, không gọi API) nằm trong `PathDraftPanel.test.tsx` và `StudentProfilePage.test.tsx`. Lint và build đều xanh |
| V. Bảo mật & Dữ liệu cá nhân | Đạt | FE chỉ ẩn/hiện: `fetchPathDraft` chỉ được gọi khi `canEdit` (`StudentProfilePage.tsx:95`, theo review-U4), panel `enabled: isStaff` (`PathDraftPanel.tsx:45`). Bảo vệ thật nằm ở BE: học viên nhận 404, đã kiểm ở `PathDraftFoundationIT`, `PathDraftGenerationIT` và `AuthorizationMatrixIT` (xem build-test-U2) |

## 4. Phát hiện

| # | Mức độ | Mô tả | File | Đề xuất |
|---|--------|-------|------|---------|
| 1 | Thấp | `AttemptPage.test.tsx` timeout 5s khi chạy cả bộ, kể cả khi maven không chạy cùng lúc (ở U1 thì chỉ timeout khi chạy song song với maven). Chạy riêng thì 11/11 xanh. Ca này không ổn định trên máy 8 GB | `frontend/src/features/tests/taking/AttemptPage.test.tsx` | Tăng `testTimeout` cho file hoặc ca này, hoặc rút ngắn thao tác chờ trong test. Không liên quan U4 |
| 2 | Thông tin | Báo cáo này không kiểm lại các phát hiện chỉ có thể xác nhận khi đọc code trong review-U4 (F1 rời tab mất chỉnh sửa, F2 a11y của hộp thoại (major), F3–F9). Test xanh không có nghĩa các phát hiện đó đã được xử lý | `specs/003-rule-based-learning-path/aidlc/review-U4.md` | Xử lý hoặc đưa vào backlog theo review-U4 trước khi đóng gate U4 |

## 5. Verdict

**PASS_WITH_NOTES**: lint 0 lỗi, prettier sạch trên 14 file U4, build xanh, vitest U4 32/32. Chạy toàn bộ vitest được 383/384: ca lỗi duy nhất là `AttemptPage.test.tsx` timeout (file của 002, ngoài U4), chạy riêng thì 11/11 xanh.
