# Build & Test Report — U4 — 002-self-signup-placement-test

- **Ngày (UTC)**: 2026-11-19 (chạy lúc ~18:00–18:35 UTC)
- **Unit**: U4 (Trình soạn bài kiểm tra — FE). Nhánh `feat/002-self-signup-placement-test`, HEAD `c8c3c7f` (merge U4; mã ở `46345bf`)
- **Tasks trong phạm vi**: T089–T106 — hoàn thành: 16/18 (T089–T104 đánh `[x]`; T105, T106 chưa làm, đánh `[ ]`)
- **Môi trường**: Node v22.21.0, npm 10.9.4, Windows 11. Chỉ kiểm frontend; U4 không có mã backend.

## 1. Build

| Thành phần | Lệnh | Kết quả | Ghi chú |
|------------|------|---------|---------|
| Cài phụ thuộc | `cd frontend && npm ci` | PASS — exit 0, "added 284 packages", "found 0 vulnerabilities" | Phải chạy: trước đó `npm ls @dnd-kit/core` báo `(empty)`, tức `node_modules` chưa có @dnd-kit. Có cảnh báo `EBADENGINE`: `machina@7.0.1` đòi node `>=22.22`, máy đang có `v22.21.0` (không chặn). |
| Frontend lint | `npm run lint` (oxlint src) | PASS — exit 0 | 17 cảnh báo, 0 lỗi. **Không có cảnh báo nào ở tệp U4** (`features/tests/**`, `features/admin/placement/**`); 17 cảnh báo đều có từ trước (giống số lượng ở báo cáo U1). |
| Frontend format | `npx prettier --check src` | PASS — exit 0 | "All matched files use Prettier code style!" |
| Frontend build | `npm run build` (`tsc -b && vite build`) | PASS — exit 0, built in 3.55s | Vẫn có cảnh báo chunk > 500 kB (`ClassroomPage`, có từ 001, không thuộc U4). |

### PERF-08 — kích thước bundle (gzip)

Cách đo: build ở nhánh hiện tại, và build ở commit gốc trong worktree tạm (`git worktree add --detach <scratchpad>/wt-c4cf3ef c4cf3ef` → `npm ci` → `npm run build` → `git worktree remove --force`). Làm tương tự với `main` (`59f6165`) vì NFR-PERF-08 lấy "`main` trước feature" làm mốc. Cả hai worktree tạm đã được gỡ. "Bundle khởi tạo" là tổng các tệp mà `dist/index.html` nạp (1 script entry, 8 `modulepreload`, 1 CSS). Số gzip của tổng này đo bằng `zlib.gzipSync` mức 9 (script tạm trong scratchpad); số của chunk index lấy theo log Vite.

| Đại lượng | `main` 59f6165 | c4cf3ef (trước U4) | c8c3c7f (sau U4) | Chênh lệch so với c4cf3ef | Chênh lệch so với main |
|-----------|---------------|--------------------|------------------|---------------------|-------------------|
| `index-*.js` gzip (Vite) | 142.50 kB | 144.84 kB | 144.93 kB | **+0.09 kB** | +2.43 kB |
| `index-*.css` gzip (Vite) | 10.44 kB | 10.45 kB | 10.99 kB | +0.54 kB | +0.55 kB |
| Tổng bundle khởi tạo gzip (10 tệp, zlib-9) | 171.93 kB | 174.32 kB | 174.94 kB | **+0.62 kB** | **+3.01 kB** |
| Chunk `TestEditorPage-*.js` gzip (Vite) | — | 0.18 kB (placeholder) | 25.54 kB (lazy) | +25.36 kB | — |

- Ngưỡng ≤ 15 KB: **ĐẠT** (+0.62 kB so với c4cf3ef; +3.01 kB so với `main` cho cả feature 002 tới U4).
- Vị trí @dnd-kit: tìm chuỗi đặc trưng `DndDescribedBy|DndLiveRegion` trong `dist/assets/*.js` thì chỉ khớp `TestEditorPage-Di8IQsgD.js`. Bản build c4cf3ef và `main` không khớp tệp nào. Trong `src`, `@dnd-kit` chỉ được import ở `frontend/src/features/tests/authoring/SortableQuestionList.tsx`. Ba trang soạn và trang PlacementSetting đều nạp lazy (`frontend/src/app/router.tsx:62-64,71`). Các chunk khác của U4 sau build: `TestLibraryPage` 3.06 kB, `PreviewPage` 2.81 kB, `PlacementSettingPage` 1.57 kB (gzip).

## 2. Test

| Bộ test | Lệnh | Pass / Fail / Skip | Ghi chú |
|---------|------|--------------------|---------|
| FE vitest toàn bộ — lần 1 | `npx vitest --run --reporter=verbose` (giống `npm run test -- --run`, thêm reporter verbose để có tên từng test) | 185 / 0 / 0 (30 tệp) | 94.79s. Có 1 cảnh báo MSW ở `TestEditorPage.test.tsx`, xem phát hiện #1 |
| FE vitest toàn bộ — lần 2 | `npm run test -- --run` | 185 / 0 / 0 (30 tệp) | 96.28s, không có stderr |
| FE vitest toàn bộ — lần 3 | `npm run test -- --run` | 185 / 0 / 0 (30 tệp) | 79.22s, không có stderr |
| Playwright smoke `e2e/test-authoring.spec.ts` (T105) | — | **NOT RUN** | T105 chưa làm, vì phải nối API thật sau khi backend U3 merge. Tệp spec chưa tồn tại. |
| Phiên thử SC-S03 / NFR-UX-01 với ≥ 2 người (T106) | — | **NOT RUN** | Phiên thử với người thật chưa diễn ra; agent không thực hiện được. |

**Test chập chờn:** chạy 3 lần, không có test nào fail (3 × 185 pass). Không xác định được test chập chờn mà developer từng gặp. Hai ứng viên quan sát được:
- Cảnh báo MSW "intercepted a request without a matching request handler" (`PUT /api/v1/tests/t1/draft`) chỉ xuất hiện ở lần 1 (1/3), xem phát hiện #1.
- Test `TestEditorPage > sửa thì sau 1,5 s gọi PUT /draft đúng một lần…` chạy mất 3325 ms ở lần 1, khá gần timeout mặc định 5000 ms của vitest (`vite.config.ts` không đặt `testTimeout`), xem phát hiện #2.

So với U1 (141 test / 24 tệp), có thêm **44 test / 6 tệp**, đúng bằng số test mới của U4. Kết quả từng tệp ở lần chạy verbose (2 lần sau chỉ có tổng nhưng cũng toàn pass):

| Tệp test (`frontend/src/features/tests/…`) | Task | Số test | Kết quả |
|--------------------------------------------|------|---------|---------|
| `authoring/editorReducer.test.ts` | T089 | 21 | 21 pass |
| `authoring/TestEditorPage.test.tsx` | T090 | 3 | 3 pass (autosave 1,5 s: 3325 ms; 422 → danh sách lỗi + focus theo path: 1912 ms; thanh tổng điểm: 834 ms) |
| `authoring/SortableQuestionList.test.tsx` | T091 | 4 | 4 pass (có test KeyboardSensor: Space nhấc / mũi tên / Space thả) |
| `authoring/AudioUploader.test.tsx` | T092 | 5 | 5 pass (chặn .ogg, chặn > 20 MB, preload="metadata", 422, 413) |
| `shared/QuestionRenderer.test.tsx` | T093 | 6 | 6 pass (đủ 3 loại câu + 2 loại nhóm, không lộ đáp án, đếm từ M-21, chỉ đọc) |
| `authoring/useAutosave.test.ts` | thêm (cho T102) | 5 | 5 pass |
| **Tổng U4** | | **44** | **44 pass** |

## 3. Review độc lập (theo constitution)

| Nguyên tắc | Kết quả (Đạt / Vi phạm / N/A) | Bằng chứng (file:dòng) |
|------------|-------------------------------|------------------------|
| I. Modular Monolith | N/A (U4 chỉ có FE) | Mã FE nằm gọn trong `frontend/src/features/tests/` và `features/admin/placement/`; `@dnd-kit` chỉ được import ở `features/tests/authoring/SortableQuestionList.tsx` (NFR-MAINT-04) |
| II. Provider-Agnostic | N/A | Không có dịch vụ ngoài mới; @dnd-kit là thư viện UI chạy trong trình duyệt |
| III. Free-First & YAGNI | Đạt | Chỉ thêm `@dnd-kit/core`, `@dnd-kit/sortable`, `@dnd-kit/utilities` (MIT, miễn phí), không thêm hạ tầng; bundle khởi tạo +0.62 kB gzip |
| IV. Kiểm thử trọng yếu | Đạt (phần FE); E2E còn thiếu | 44 test vitest mới đều pass trong 3/3 lần chạy; lint/build xanh. E2E smoke (T105) chưa có, vì phụ thuộc U3 |
| V. Bảo mật & Dữ liệu cá nhân | N/A ở FE (phân quyền thật do backend U3 kiểm) | Route soạn bài ở nhánh admin và teacher (`frontend/src/app/router.tsx:110-113,135-137`); test `QuestionRenderer` xác nhận không lộ đáp án đúng ở giao diện làm bài. Không có `dangerouslySetInnerHTML` hay `localStorage` trong `features/tests`, `features/admin/placement` |

## 4. Phát hiện

| # | Mức độ | Mô tả | File | Đề xuất |
|---|--------|-------|------|---------|
| 1 | Thấp (có thể gây chập chờn) | Ở lần chạy 1/3, MSW cảnh báo có `PUT http://localhost:8080/api/v1/tests/t1/draft` không khớp handler nào. Body chứa câu ESSAY vừa thêm, nên request đến từ test "thanh tổng điểm…". Request được gửi khi `afterEach` đã `server.resetHandlers()` (có thể là autosave hẹn giờ hoặc flush khi rời trang), lúc đó handler `server.use` của test đã bị gỡ, nên request đi ra mạng thật. Kết quả phụ thuộc thời gian; không làm test fail trong 3 lần chạy. | `frontend/src/features/tests/authoring/TestEditorPage.test.tsx:70-74,169-185` | Unmount (`cleanup()`) trước `resetHandlers`, hoặc đặt handler PUT draft mặc định trong `setupServer`; cân nhắc `server.listen({ onUnhandledRequest: 'error' })` để lỗi lộ ra rõ |
| 2 | Thấp | Test autosave dùng fake timers (`shouldAdvanceTime`) chạy 3325 ms, gần timeout mặc định 5000 ms. Khi máy bận, test này có thể vượt timeout. | `frontend/src/features/tests/authoring/TestEditorPage.test.tsx:86-118` | Theo dõi; nếu fail vì timeout thì tiến đồng hồ bằng `vi.advanceTimersByTimeAsync` thay vì chờ thời gian thật, hoặc đặt timeout riêng cho test |
| 3 | Thông tin | T105 (nối API thật + Playwright `e2e/test-authoring.spec.ts`) và T106 (phiên thử với ≥ 2 người) chưa làm, nên SC-S03/NFR-UX-01 chưa đo được bằng người thật | `specs/002-self-signup-placement-test/tasks.md:258-259` | Làm sau khi U3 merge; ghi kết quả T106 vào báo cáo này |
| 4 | Thông tin | `npm ci` cảnh báo `EBADENGINE`: `machina@7.0.1` đòi node `>=22.22`, máy đang dùng `v22.21.0` | `frontend/package-lock.json` | Nâng Node lên ≥ 22.22 để khỏi cảnh báo; không ảnh hưởng kết quả build/test |
| 5 | Thông tin | Cảnh báo chunk > 500 kB khi build (có từ 001) | bundle `ClassroomPage` | Không thuộc U4 |

## 5. Verdict

**PASS_WITH_NOTES**: phần đã làm của U4 (T089–T104) đạt: lint, prettier và build xanh; vitest 185/185 pass trong 3/3 lần chạy (44 test mới của U4 đều pass); PERF-08 đạt (+0.62 kB gzip so với c4cf3ef, +3.01 kB so với `main`, @dnd-kit chỉ có trong chunk lazy `TestEditorPage`). T105 và T106 là NOT RUN vì phụ thuộc U3 và cần phiên thử với người.

## Review

Reviewer độc lập (AI-DLC verify), 2026-11-20, chỉ đọc mã ở `46345bf` / `c8c3c7f`. Không chạy lại build/test; dựa trên đọc mã và kết quả ở mục 1–2.

**Constitution**
- Phân quyền: FE chỉ ẩn/hiện. `TestLibraryPage.tsx:89` (`canEdit`) chỉ ẩn nút; route soạn nằm dưới nhánh admin/teacher (`router.tsx:110-113,135-137`); mock trả 404 khi không phải chủ (`tests-authoring.ts:337-339`). FE không thay lớp bảo vệ của backend. **Đạt.**
- Tiếng Việt: toàn bộ nhãn, `aria-label`, thông điệp lỗi và hướng dẫn đọc màn hình của dnd-kit (`SortableQuestionList.tsx:26-28,62-69`) là tiếng Việt. Các mã lỗi U4 dùng (`TEST_INVALID`, `FILE_TYPE_NOT_ALLOWED`, `FILE_TOO_LARGE`) có thông điệp (`useApiErrorToast.ts:40-43`). **Đạt (UX-03 cho phần U4).**
- Stack: React + Vite + TS + Tailwind. Phụ thuộc mới chỉ có @dnd-kit, nằm trong chunk lazy. **Đạt.**
- Style: tiêu đề `font-serif`. Các lớp `slate/indigo/emerald/blue/rose` đã được định nghĩa lại theo bảng ngà/đất nung trong `index.css:25-95`. `grep` không thấy `lucide` hay emoji trong `features/tests/**` và `features/admin/placement/**`. Nút dùng chữ ("Kéo", "Lên", "Xuống"). **Đạt.**

**Tasks T089–T106**: T089–T104 đánh `[x]`, đã đối chiếu từng tệp và đều có mã thật. T105 và T106 đúng là chưa làm: `e2e/test-authoring.spec.ts` chưa có và chưa có phiên thử với người. Xác nhận để **mở** cả hai (`tasks.md:258-259`).

**NFR**
- UX-01 (phần tính năng): có thanh "Thêm câu" 5 nút, sửa tại chỗ, nhân bản, xóa có hoàn tác, tự lưu 1,5 s, danh sách lỗi bấm được để nhảy tới chỗ sai, thanh tổng điểm theo kỹ năng dính trên đầu. Phần đo với người thật (T106) chưa làm.
- UX-05: mỗi dòng có nút Lên/Xuống kèm `aria-label`, cùng `KeyboardSensor` + `sortableKeyboardCoordinates`. Tay kéo là `<button>` thật. Có test dùng bàn phím. **Đạt.** Còn một lỗi nhỏ về focus (F11).
- PERF-08: **đạt** (xem mục 1).
- MAINT-04: không có phụ thuộc backend. FE thêm `@dnd-kit/utilities` ngoài hai gói đã nêu (F8).

**Contract / mock**: các handler trong `tests-authoring.ts` khớp path, method và mã lỗi của mục "learning — soạn bài" (`rest-api.md:46-60`). Preview trả `PaperView` không có `correct`/`explanation`/`rubric` (`tests-authoring.ts:258-280`). Có vài chỗ lệch nhỏ (F13, F14).

**Kiểm tra theo yêu cầu**
- Đáp án ở PreviewPage: kiểu `PaperOption` chỉ có `{id, text}` (`types.ts:211-214`). `QuestionRenderer` không đọc `correct`, `explanation` hay `rubric`. **Không lộ đáp án.**
- Object URL: được thu hồi trong cleanup của effect (`useMediaObjectUrl.ts:32-35`). Còn một khe rò hiếm gặp và một trường hợp trả về URL đã thu hồi (F5).
- Hoàn tác: reducer khôi phục đúng vị trí (đã có test). Nút "Hoàn tác" trên toast lại hoàn tác mục cuối cùng, không phải mục của chính toast đó (F1).
- Tự lưu khi rời trang: khi unmount thì gửi PUT, khi đóng tab thì `beforeunload` hỏi lại. Nếu lần gửi khi unmount lỗi thì mất dữ liệu mà không báo (F3).
- Kéo thả bằng bàn phím: đạt (xem UX-05).
- Các điểm developer làm khác task: mặc định kỹ năng theo loại câu (hợp lý, test đã theo, nhưng `tasks.md` T089 chưa sửa câu chữ); `@dnd-kit/utilities` (F8); đổi loại câu tại chỗ (F9); `cefrBandsProblem` (đạt, kiểm số nguyên 1–100 tăng dần, chỉ đưa bảng hợp lệ vào nháp); `fetchTestMedia`/`useMediaObjectUrl`/`MediaAudio` (đúng R-19: có Authorization, 401 thì refresh rồi thử lại); `labels.ts` riêng (hợp lý, dùng chung cho U6/U8).
- Test chập chờn: đã xác định được nguyên nhân (F6, F7).

## Findings

| # | Mức | Mô tả | Bằng chứng | Đề xuất sửa |
|---|-----|-------|------------|-------------|
| F1 | NON-BLOCKING (major) | Nút "Hoàn tác" trên toast gửi `UNDO`, mà `UNDO` luôn lấy mục **cuối** của ngăn xếp. Xóa A rồi xóa B, sau đó bấm "Hoàn tác" ở toast của A thì B được khôi phục. Sai với kỳ vọng của S-US2.7 AC4. | `TestEditorPage.tsx:118-120`; `editorReducer.ts:513-516` | Gắn `id` cho mỗi `UndoEntry` và thêm action `UNDO_ENTRY {id}` cho toast. Cách đơn giản hơn: dùng một `id` toast cố định (`toast(..., { id: 'undo' })`) để toast mới thay toast cũ, như vậy toast luôn ứng với mục cuối. |
| F2 | NON-BLOCKING | `onPreview` điều hướng sang xem trước kể cả khi `flush()` không lưu được: `flush` nuốt lỗi, nhánh `catch` không bao giờ chạy. Người soạn sẽ xem trước bản cũ mà không được báo. | `TestEditorPage.tsx:130-137`; `useAutosave.ts:53-58,76-85` | Sau `flush()`, kiểm `autosave.dirty()` giống `onPublish` (`:143`). Nếu còn dirty thì báo "Chưa lưu được bản nháp" và không điều hướng. |
| F3 | NON-BLOCKING (major) | Rời trang trong SPA khi còn thay đổi chưa lưu: cleanup gửi PUT rồi `.catch(() => {})`. Nếu PUT lỗi (mất mạng, 5xx) thì thay đổi mất mà không có thông báo, trái S-US2.7 AC5. `beforeunload` chỉ gọi `preventDefault()`, không đặt `returnValue`, nên một số trình duyệt cũ không hỏi lại. | `useAutosave.ts:87-104` | Dùng `useBlocker` của react-router khi `dirty()` hoặc `status==='error'` để hỏi trước khi rời. Trong `onBeforeUnload` thêm `event.returnValue = ''`. |
| F4 | NON-BLOCKING | Xóa trống ô Điểm thì giá trị thành `NaN`, khi gửi đi `JSON.stringify` đổi thành `null`. Nếu backend U3 từ chối `points: null` ở PUT /draft (400) thì **cả bản nháp** không lưu được và tự lưu thử lại mãi. Mock chấp nhận nên test không phát hiện. `wordLimit`/`maxPlays` cũng nhận số thập phân, số 0 hoặc số âm. | `QuestionEditors.tsx:54-56,255-263,265-274,543-557`; `editorReducer.ts:138-152` | Ở T105, xác nhận PUT /draft nhận `points: null` (contract liệt kê "câu thiếu điểm" là lỗi khi xuất bản nên nháp phải nhận được). Nếu không nhận thì đổi `NaN` thành `null` một cách tường minh và thêm test. Làm tròn và chặn `wordLimit`/`maxPlays` ≥ 1. |
| F5 | NON-BLOCKING | `useMediaObjectUrl` có hai lỗi: (a) nếu callback `.then` chạy sau khi cleanup đã chạy thì `createObjectURL` vẫn được gọi, URL đó không bao giờ bị thu hồi (rò, hiếm gặp); (b) đổi tệp theo thứ tự A→B→A thì `state` vẫn giữ URL của A đã bị thu hồi, hook trả URL hỏng cho tới khi tải xong lần mới. | `useMediaObjectUrl.ts:23-35,39` | Trong `.then`, thêm `if (controller.signal.aborted) return` trước `createObjectURL`. Trong cleanup gọi `setState(null)`, hoặc gắn token của effect vào state. |
| F6 | NON-BLOCKING | Nguyên nhân cảnh báo MSW (phát hiện #1): `globals: true` khiến RTL tự đăng ký `afterEach(cleanup)` lúc import. Vitest chạy hook after theo thứ tự ngăn xếp, nên `server.resetHandlers()` của tệp chạy **trước** cleanup. Sau đó unmount gọi `doSave` (revision 1 sau khi thêm Tự luận), request PUT không còn handler nào khớp. Request luôn được gửi; cảnh báo có hiện hay không chỉ phụ thuộc thời điểm. | `TestEditorPage.test.tsx:60-69,169-185`; `useAutosave.ts:95-99`; `vite.config.ts:14` | Thêm handler PUT /draft mặc định vào `setupServer(...)`, hoặc gọi `cleanup()` trước `resetHandlers()`. Đặt `server.listen({ onUnhandledRequest: 'error' })` để lỗi lộ ra rõ. |
| F7 | NON-BLOCKING | Test tự lưu mất 3,3 s vì `shouldAdvanceTime` cộng với `waitFor` và `user.type` chờ thời gian thật, nên dễ vượt timeout 5 s khi máy bận. | `TestEditorPage.test.tsx:86-118` | Thay `waitFor` sau `advanceTimersByTimeAsync` bằng kiểm tra đồng bộ, dùng `userEvent.setup({ delay: null, advanceTimers })`. Hoặc đặt timeout riêng cho test (`it(..., 10_000)`). |
| F8 | NON-BLOCKING | Phần tài liệu lệch với mã: NFR-MAINT-04, T094 và R-15 chỉ nêu `core` và `sortable`, nhưng mã thêm `@dnd-kit/utilities`, chỉ để dùng `CSS.Translate`. Gói này vốn đã là phụ thuộc gián tiếp của `sortable`. T089 ghi mặc định `skill=GRAMMAR_VOCAB` cho cả 5 loại, còn mã và test dùng WRITING/LISTENING/READING. | `frontend/package.json:19`; `SortableQuestionList.tsx:19`; `nfr.md:101`; `tasks.md:239,247` | Ghi nhận cả hai thay đổi vào `nfr.md`, `tasks.md` và `research.md`. Nếu muốn bám sát MAINT-04 thì tự viết `translate3d(...)` và bỏ `utilities`. |
| F9 | NON-BLOCKING | Đổi loại câu từ Nhiều đáp án sang Một đáp án sẽ **âm thầm cắt** các lựa chọn thứ 7, 8 và bỏ các đánh dấu đúng thừa. Thao tác này không có mục hoàn tác, nên dữ liệu mất. | `editorReducer.ts:377-390` | Đẩy một `UndoEntry` (ảnh chụp câu) trước khi đổi loại. Hoặc khóa lựa chọn "Một đáp án" khi câu đang có hơn 6 lựa chọn, kèm lời giải thích. |
| F10 | NON-BLOCKING | Hoàn tác xóa một lựa chọn đang được đánh dấu đúng vào câu Một đáp án, trong khi câu đó đã có đáp án đúng khác, sẽ tạo ra câu có 2 đáp án đúng. | `editorReducer.ts:533-536` | Khi khôi phục vào câu SINGLE mà đã có đáp án đúng thì khôi phục lựa chọn với `correct:false`, hoặc bỏ đánh dấu các lựa chọn còn lại. Thêm test. |
| F11 | NON-BLOCKING | A11y: bấm "Lên" tới vị trí đầu hoặc "Xuống" tới vị trí cuối thì nút đó chuyển `disabled`, focus rơi về `body`. Người dùng bàn phím mất vị trí. | `SortableQuestionList.tsx:151-172` | Dùng `aria-disabled` kèm bỏ qua click thay cho `disabled`, hoặc chuyển focus sang nút còn lại sau khi di chuyển. |
| F12 | NON-BLOCKING (minor) | `issues` dựa theo chỉ số mảng nên bị lệch ngay sau khi kéo thả hoặc xóa, cho tới khi lần tự lưu kế tiếp trả về danh sách mới (≤ 1,5 s + RTT). Trong lúc đó ô báo lỗi và `describePath` có thể chỉ sai câu. Điều kiện `draftVersion && …` luôn đúng. | `TestEditorPage.tsx:186,238-246`; `editorReducer.ts:264-272` | Sau mọi thay đổi cấu trúc (MOVE_*, REMOVE_*, UNDO) thì xóa `issues`, hoặc làm mờ panel cho tới khi lưu xong. Bỏ điều kiện thừa. |
| F13 | NON-BLOCKING (minor) | Mock `POST /test-media` không kiểm đuôi hay dung lượng, nên không có 422/413 để thử luồng phía server khi chạy với mock. Mock `duplicate` không kiểm quyền xem bài nguồn. | `tests-authoring.ts:516-519,583-590` | Thêm nhánh 422 `FILE_TYPE_NOT_ALLOWED` / 413 `FILE_TOO_LARGE` theo tên tệp. Kiểm quyền xem như `GET /tests`. |
| F14 | NON-BLOCKING (minor) | Body PUT /draft trong contract không có `id`, nhưng `toDraft` vẫn gửi `id` của nhóm, câu và lựa chọn đã tải về (`...g`, `...q`, `...o`). | `editorReducer.ts:144-149`; `rest-api.md:50` | Ở T105, thống nhất với U3: backend bỏ qua `id`, hoặc dùng `id` để giữ định danh câu ổn định. Sau đó cập nhật contract hoặc bỏ `id` khỏi `toDraft`. |
| F15 | Thông tin | Xác nhận T105 (nối API thật + Playwright smoke) và T106 (phiên thử SC-S03/UX-01 với ≥ 2 người) **còn mở**. | `tasks.md:258-259` | Làm sau khi U3 merge. Ghi kết quả T106 vào báo cáo này. |

**Verdict đề xuất: PASS_WITH_NOTES**: không có vi phạm MUST của constitution và các story, NFR của U4 được đáp ứng ở mức FE, nhưng nên sửa F1–F3 (hoàn tác sai mục, xem trước bản cũ, mất thay đổi khi rời trang lúc lưu lỗi) và F6 (test chập chờn) trước demo; T105, T106 còn mở.
