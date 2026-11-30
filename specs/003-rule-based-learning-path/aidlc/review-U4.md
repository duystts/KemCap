# Review độc lập — U4 (T033–T039, T043, review-U1 F10), feature 003 — phía frontend

**Ngày**: 2026-12-01 · **Người review**: reviewer AI-DLC độc lập (chỉ đọc code, không chạy build/test)
**Phạm vi**: `frontend/src/features/learning/path/{LearningPathEditor.tsx, LearningPathEditor.test.tsx,
LearningPathView.tsx, ArchivedPaths.tsx, vnDate.ts, draft/{PathDraftPanel.tsx, PathDraftPanel.test.tsx,
DiagnosisSummary.tsx, draftState.ts}}`, `features/catalog/profiles/{StudentProfilePage.tsx, StudentProfilePage.test.tsx,
StudentsListPage.tsx, StudentsListPage.test.tsx}`, `mocks/handlers/learning.ts`. Không review `backend/**` (unit khác đang sửa).
**Đối chiếu**: constitution 1.1.0, spec.md (US2, US3, FR-P10–P17, Clarifications), aidlc/stories.md (S-US2.1–2.5,
S-US3.1/3.2, S-X.1), aidlc/nfr.md (UX-01..03, SEC-04, REL-04), contracts/rest-api.md, data-model.md, quy ước UI đã duyệt.

Lưu ý: reviewer không có công cụ chạy lệnh (không xem được `git diff`, không chạy `npm run lint/test/build`); đánh giá dựa trên
đọc nội dung file hiện tại. Cần bằng chứng `npm test` xanh trước khi đánh dấu gate U4 "verified".

## Review

### Constitution

| Nguyên tắc | Kết quả | Ghi chú |
|---|---|---|
| I. Ranh giới module | Không áp dụng | Chỉ FE. |
| II. Provider-agnostic | Không áp dụng | Không có dịch vụ ngoài. |
| III. YAGNI | Đạt (ghi chú) | Không thêm phụ thuộc. Prop `onSave`/`askReason` của `LearningPathEditor` dạng hộp thoại hiện chỉ dùng trong test (F8). `ConfirmDialog` cục bộ trùng chức năng `components/ConfirmDialog.tsx` (F2). |
| IV. Test | Đạt | `PathDraftPanel.test.tsx` 11 ca phủ T039/T043 (xem, lưu không lý do, duyệt có/không lộ trình cũ, 409/404, quyền học viên/GV khác, Bỏ, Sinh lại, không kết quả). `LearningPathEditor.test.tsx` giữ 3 ca 001 + 1 ca `onSave/askReason=false`. Thiếu vài ca biên (F6). |
| V. Phân quyền | Đạt | FE chỉ ẩn/hiện: `PathDraftPanel` `enabled: isStaff` (`PathDraftPanel.tsx:45`), `StudentProfilePage` gọi `fetchPathDraft` chỉ khi `canEdit` (`StudentProfilePage.tsx:95`), panel chỉ render khi `canEdit` (`:374`); bảo vệ thật nằm ở BE (404 qua `PathDraftAccess`). |

### Acceptance criteria

| Story | Kết quả | Bằng chứng |
|---|---|---|
| S-US2.1 xem nháp + tóm tắt | Đạt | `DiagnosisSummary.tsx:31-89` (mức tổng, kỹ năng theo `SKILL_ORDER` + "Chưa đánh giá", chủ đề yếu sai/tổng, loại kiến thức, mức từ vựng, ngày làm theo giờ VN); không có trường đáp án. Bố cục tóm tắt cạnh cây (`PathDraftPanel.tsx:233-251`). |
| S-US2.2 sửa không lý do, chống sửa chồng | Đạt | `PathTreeEditor askReason={false}` (`PathDraftPanel.tsx:241`); 404 và 409 → `DRAFT_CHANGED_MESSAGE` + nút "Tải lại" (`draftState.ts:10-17`, `PathDraftPanel.tsx:52-59,119-129`). |
| S-US2.3 duyệt khi chưa có lộ trình | Đạt | Một nút, không hộp thoại (`PathDraftPanel.tsx:166-173`); dòng nguồn ở `LearningPathView.tsx:81-85`. |
| S-US2.4 duyệt thay, bắt lý do | Đạt | Hộp lý do khi `hasActivePath`, nút xác nhận vô hiệu khi lý do rỗng (`PathDraftPanel.tsx:253-280`); lưu trữ hiện qua `ArchivedPaths`. Lưu ý trạng thái `hasActivePath` có thể cũ (F4). |
| S-US2.5 nhãn chờ duyệt | Đạt | Hồ sơ: `StudentProfilePage.tsx:91-98,166-174`; danh sách: `StudentsListPage.tsx:28-35,105-112`; nhãn mất sau duyệt/bỏ nhờ invalidate `['path-drafts']` và `pathDraftKey`. |
| S-US3.1 Bỏ | Đạt | Hộp xác nhận, hủy thì giữ (`PathDraftPanel.tsx:282-296`). |
| S-US3.2 Sinh lại | Đạt (ghi chú) | Cảnh báo mất chỉnh sửa (`:298-312`), vô hiệu + giải thích khi `latestPlacement=null` (`:203,224-228`), nút "Sinh bản nháp từ test đầu vào" khi chưa có nháp (`:132-151`). Nút vẫn hiện ngay sau khi duyệt (F3). |
| S-X.1 / NFR-SEC-04 (FE) | Đạt | Học viên: panel không render, không gọi API (`PathDraftPanel.test.tsx:181-187`, `StudentProfilePage.test.tsx:250-257`); trang học viên chỉ thêm dòng nguồn và lộ trình đã lưu trữ, không có dấu hiệu nháp. |
| NFR-UX-03 / giờ VN | Đạt | `vnDate.ts` dùng `timeZone: 'Asia/Ho_Chi_Minh'`; 3 mã lỗi mới có thông điệp tiếng Việt (`useApiErrorToast.ts:57-59`). |
| NFR-REL-04 (FE) | Đạt | Như S-US2.2; có test 409 khi lưu và 404 khi bỏ nháp đã bị thay. |
| review-U1 F10 | Đã xử lý | `resetPathDraftMock` reset `mockRevisions`, `mockPaths`, `mockArchived`, `mockLatestPlacement` (`learning.ts:259-267`); mục kỹ năng/loại kiến thức không còn objective tự đặt (`learning.ts:226-233`), khớp data-model.md (chỉ chặng 1, 2 có objective). |

### Tách `LearningPathEditor` (T033) — hành vi 001

Giữ nguyên: `needsReason = askReason ?? Boolean(existingPath)` (`LearningPathEditor.tsx:175`) → sửa lộ trình đang dùng vẫn bắt
lý do qua `ReasonDialog` (kiểm rỗng ở `:574-577`), tạo mới không hỏi; `defaultSave` gửi `reason` + `version` như cũ
(`:177-194`); lỗi mặc định vẫn qua `useApiErrorToast`; `onSaved` vẫn invalidate `['learning-path', studentId]`, toast, đóng.
Test 001 (`LearningPathEditor.test.tsx:52-99`) vẫn khẳng định PUT có `reason`/`version`. Không thấy hồi quy.

### Đánh giá các điểm lệch developer báo

1. **ArchivedPaths gắn trong `LearningPathView` thay vì `StudentLearningPathPage`** — Chấp nhận. `LearningPathView` dùng chung cho
   trang học viên (`StudentLearningPathPage.tsx:18`) và tab Lộ trình của GV/giáo vụ, nên cả hai phía đều xem được lộ trình cũ (đúng
   FR-P13 "vẫn xem được"). Danh sách chỉ render khi có ACTIVE (`LearningPathView.tsx:176` nằm sau nhánh `!path`); vì ARCHIVED chỉ
   sinh khi duyệt (luôn tạo ACTIVE) nên không mất dữ liệu hiển thị. Cần cập nhật câu chữ T037 trong tasks.md/audit (F9).
2. **Duyệt vô hiệu khi còn thay đổi chưa lưu hoặc nháp rỗng** — Chấp nhận, đúng tinh thần chống mất dữ liệu: nếu cho duyệt khi
   `dirty`, BE sẽ duyệt bản đã lưu và người dùng mất chỉnh sửa mà tưởng đã duyệt. Lý do vô hiệu được hiện bằng chữ (`:229`). Nháp
   rỗng thực tế khó xảy ra vì trình sửa chặn lưu 0 chặng (`LearningPathEditor.tsx:121-124`) và bộ sinh luôn có chặng dự phòng; giữ
   kiểm FE là phòng thủ hợp lý, BE vẫn trả 422.
3. **409 `PATH_DRAFT_EXISTS` cũng hiện thông điệp tải lại** — Chấp nhận. Chỉ xảy ra ở nút "Sinh bản nháp" (`replace=false`) khi hệ
   thống/người khác vừa tạo nháp; tải lại để thấy nháp mới là hành động đúng, không mất dữ liệu. Nên ghi bổ sung vào
   contracts/rest-api.md dòng 42 (F9). Lưu ý phụ: mọi 404 đều bị coi là "nháp thay đổi", kể cả khi GV vừa mất quyền phụ trách (F5).
4. **Sau khi duyệt vẫn hiện nút "Sinh bản nháp từ test đầu vào"; đề xuất BE thêm `sourceAttemptId` vào `PathDto`** — Đồng ý đây là
   vấn đề UX (F3), nhưng không nhất thiết phải đổi `PathDto`: FE đã có đủ dữ liệu để so (`latestPlacement.submittedAt` trong
   `DraftState` với `sourceSubmittedAt` của lộ trình đang dùng). Nếu muốn so chính xác theo lượt, phương án gọn hơn là thêm một
   trường vào `DraftState` (vd. `activeFromLatestPlacement: boolean`) vì panel đọc `DraftState`, thay vì mở rộng `PathDto` mà học viên
   cũng nhận. Cả hai đều là thay đổi contract của U3 → cần thống nhất với unit BE đang sửa.

## Findings

### F1 — minor — Hành vi chống mất dữ liệu chưa phủ việc rời tab/trang
- **Bằng chứng**: `PathDraftPanel.tsx:36,249` chỉ dùng `dirty` để khóa nút Duyệt; `StudentProfilePage.tsx:53-62,371-377` đổi tab là
  unmount panel; không có `beforeunload`/`useBlocker`. Sửa nháp 10–15 mục (NFR-UX-01) rồi bấm nhầm tab khác hoặc link thông báo
  là mất hết, không cảnh báo. (Bỏ/Sinh lại thì đã có hộp xác nhận nói rõ chỉnh sửa sẽ mất — ổn.)
- **Đề xuất**: khi `dirty`, đăng ký `beforeunload` trong `PathTreeEditor`, và trong `StudentProfilePage.setActiveTab` hỏi
  `window.confirm('Bản nháp có thay đổi chưa lưu. Rời đi?')` (hoặc `useBlocker` của react-router). Có thể đưa về backlog nếu thiếu
  thời gian, nhưng nên làm trước demo 10/12.

### F2 — major — Hộp thoại của panel không quản lý focus/bàn phím (a11y)
- **Bằng chứng**: `PathDraftPanel.tsx:317-362` tự dựng `role="dialog"` nhưng không đưa focus vào hộp thoại, không bẫy Tab, không
  đóng bằng Esc, không trả focus về nút đã mở. Người dùng bàn phím sau khi bấm "Duyệt" vẫn đứng ở nút phía sau lớp phủ, Tab đi qua
  các ô của trình sửa bị che. Dự án đã có sẵn giải pháp: `components/useModalKeyboard.ts` (focus vào, Esc, vòng Tab, trả focus) và
  `components/ConfirmDialog.tsx` (thẻ `<dialog>` gốc).
- **Đề xuất**: dùng `components/ConfirmDialog` (prop `description` nhận ReactNode nên chứa được textarea lý do) hoặc gắn
  `useModalKeyboard(ref, onCancel)` vào `ConfirmDialog` cục bộ; với hộp duyệt, focus đầu tiên nên rơi vào textarea "Lý do thay lộ
  trình". Thêm một ca Vitest: mở hộp duyệt → `document.activeElement` là textarea; Esc đóng. (`ReasonDialog` của 001 cùng lỗi, ngoài
  phạm vi 003 nhưng nên sửa cùng lúc vì dùng chung file.)

### F3 — minor — Sau khi duyệt, panel mời "Sinh bản nháp từ test đầu vào" từ chính lượt vừa duyệt
- **Bằng chứng**: `PathDraftPanel.tsx:132-151` hiện khối "Học viên có kết quả test đầu vào ngày … nhưng chưa có bản nháp lộ trình"
  mỗi khi `draft=null && latestPlacement`, kể cả ngay sau khi duyệt; test còn khẳng định hành vi này (`PathDraftPanel.test.tsx:116-119`).
  Bấm vào sẽ sinh lại một nháp trùng từ cùng lượt (T041 không bỏ qua lượt đã duyệt), làm nhãn "Có lộ trình chờ duyệt" xuất hiện lại —
  dễ gây nhầm trong kịch bản demo T046.
- **Đề xuất**: FE-only: đọc `['learning-path', studentId]` (đã có cache) và ẩn khối khi
  `activePath?.source === 'PLACEMENT' && activePath.sourceSubmittedAt === latestPlacement.submittedAt`, hoặc giữ nút nhưng đổi chữ
  "Lộ trình đang dùng đã lập từ kết quả này" + nút phụ "Sinh lại". Nếu cần so theo lượt, ưu tiên thêm cờ vào `DraftState` thay vì
  `sourceAttemptId` trong `PathDto` (thống nhất với U3, cập nhật contracts). Sửa test `:116-119` theo hành vi mới.

### F4 — minor — `hasActivePath` có thể cũ sau khi tạo lộ trình 001 cùng màn
- **Bằng chứng**: khi có nháp và chưa có ACTIVE, `LearningPathView.tsx:29-50` vẫn hiện nút "Tạo lộ trình" (001) ngay dưới panel;
  `LearningPathEditor.tsx:203-204` chỉ invalidate `['learning-path', studentId]`, không invalidate `pathDraftKey`. Sau đó bấm Duyệt
  trên panel đi nhánh không hỏi lý do (`PathDraftPanel.tsx:167-171`) → BE trả 400 `VALIDATION_FAILED` (`reason`) chỉ thành toast, người
  dùng không có chỗ nhập lý do cho tới khi tải lại trang.
- **Đề xuất**: trong `onSaved` của `LearningPathEditor` (001) invalidate thêm `['path-draft', studentId]`; và/hoặc trong `handleError` của
  panel, khi lỗi là `VALIDATION_FAILED` có field `reason` thì invalidate `key` rồi mở hộp lý do. Cân nhắc ẩn nút "Tạo lộ trình" khi đang
  có nháp (gợi ý duyệt nháp thay vì tạo song song).

### F5 — minor — Mọi 404 đều coi là "Bản nháp vừa thay đổi"; tải lại có thể giữ dữ liệu cũ
- **Bằng chứng**: `draftState.ts:13` coi mọi 404 là nháp đổi. Nếu GV vừa bị đổi phụ trách (S-X.1 #4), thao tác trả 404 → hiện thông
  điệp tải lại; bấm "Tải lại" (`PathDraftPanel.tsx:66-71`) thì GET cũng 404, nhưng TanStack Query giữ `data` cũ khi refetch lỗi nên
  `PathDraftPanel.tsx:115` vẫn render nháp cũ và người dùng lặp vòng lỗi.
- **Đề xuất**: ở `PathDraftPanel.tsx:115` trả `null` khi `query.isError` (hoặc `queryClient.removeQueries({ queryKey: key })` trong
  `reload`) để panel biến mất khi mất quyền; đúng tinh thần FR-P10 "nhận Không tìm thấy".

### F6 — minor — Thiếu vài ca Vitest biên
- **Bằng chứng**: `PathDraftPanel.test.tsx` không có ca: duyệt nhận 422 `PATH_DRAFT_EMPTY` hoặc 400 `reason` (toast, hộp thoại giữ
  nguyên); nút "Sinh bản nháp" nhận 409 `PATH_DRAFT_EXISTS` (điểm lệch 3); nhãn "Có lộ trình chờ duyệt" ở hồ sơ mất sau khi duyệt.
- **Đề xuất**: thêm 2–3 ca dùng `server.use(...)` như ca 409 hiện có (`:141-163`).

### F7 — info — Màu và kiểu chữ
- **Bằng chứng**: `PathDraftPanel.tsx:184`, `StudentProfilePage.tsx:170`, `StudentsListPage.tsx:108` dùng `amber-100/800` — palette này đã
  được định nghĩa lại trong `index.css` (có cả chế độ tối) và đã dùng cho "Cần tư vấn mục tiêu", nên chấp nhận. Tiêu đề panel/tóm tắt/lưu
  trữ dùng `font-serif`; chỉ có chữ, không icon, không emoji. Đạt quy ước UI.
- **Đề xuất**: không cần sửa.

### F8 — info — Prop `onSave`/`askReason` của `LearningPathEditor` (hộp thoại) chưa có nơi dùng thật
- **Bằng chứng**: `LearningPathEditor.tsx:159-163,175,202`; bản nháp dùng `PathTreeEditor` (`PathDraftPanel.tsx:237`), chỉ test
  `LearningPathEditor.test.tsx:101-128` dùng prop mới.
- **Đề xuất**: giữ (đúng chữ T033, chi phí nhỏ) hoặc bỏ để gọn theo YAGNI; không chặn.

### F9 — info — Tài liệu lệch với code
- **Bằng chứng**: tasks.md T037 ghi sửa `StudentLearningPathPage.tsx` nhưng code gắn `ArchivedPaths` ở `LearningPathView.tsx:176`
  (điểm lệch 1); contracts/rest-api.md:42 chỉ nêu 404 và 409 `CONCURRENT_MODIFICATION`, code thêm `PATH_DRAFT_EXISTS`
  (`draftState.ts:15`, điểm lệch 3); quyết định khóa Duyệt khi `dirty` (điểm lệch 2) chưa có trong nfr.md UX-01.
- **Đề xuất**: ghi 3 điểm lệch vào audit.md của 003 và sửa câu chữ T037 + contracts dòng 42 khi chốt gate U4.

## Verdict đề xuất

**PASS_WITH_NOTES** — U4 đáp ứng đủ acceptance của US2/US3 phía FE, giữ nguyên hành vi 001 và không lộ dấu hiệu nháp cho học viên;
cần sửa F2 (focus hộp thoại, có sẵn `useModalKeyboard`) và nên xử lý F3/F4 trước demo, các mục còn lại là minor/info.
