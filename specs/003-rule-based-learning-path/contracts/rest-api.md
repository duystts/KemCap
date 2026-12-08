# REST API — 003

Base `/api/v1`, JSON, lỗi theo định dạng chung của 001 (`code`, `message`, `fieldErrors`). "Staff" = ADMIN hoặc TEACHER đang phụ trách học viên (`PathDraftAccess`, research R-07); người khác → **404 `NOT_FOUND`**.

## DTO

```ts
type DraftDto = {
  id: string; studentId: string; title: string; version: number;
  generatedAt: string;               // createdAt
  generatedBy: string | null;        // null = hệ thống tự sinh
  sourceAttemptId: string;
  diagnosis: DiagnosisSnapshot;      // data-model.md
  milestones: PathDto['milestones']; // như lộ trình 001
};
type DraftState = {
  draft: DraftDto | null;
  latestPlacement: { attemptId: string; submittedAt: string } | null; // null → nút Sinh lại vô hiệu
  hasActivePath: boolean;            // true → duyệt cần lý do
};
type DraftListItem = { studentId: string; pathId: string; generatedAt: string };
// PathDto (001) thêm: source: 'TEACHER'|'PLACEMENT', sourceSubmittedAt?, approvedAt?, approvedBy?, archivedAt?
```

## Endpoint

| Method & path | Quyền | Body | Trả | Lỗi |
|---|---|---|---|---|
| `GET /students/{studentId}/path-draft` | Staff | | 200 `DraftState` | 404 |
| `POST /students/{studentId}/path-draft` (sinh lại) | Staff | `{ replace: boolean }` | 201 `DraftDto` | 409 `PATH_DRAFT_EXISTS` khi có nháp và `replace=false`; 422 `NO_PLACEMENT_RESULT`; 409 `ANONYMIZED` |
| `PUT /path-drafts/{pathId}` | Staff | `{ spec: PathSpec, version }` | 200 `DraftDto` | 400 `VALIDATION_FAILED`; 409 `CONCURRENT_MODIFICATION` (kể cả nháp đã bị thay/xóa → 404) |
| `POST /path-drafts/{pathId}/approve` | Staff | `{ version, reason?: string }` | 200 `PathDto` (ACTIVE) | 400 `VALIDATION_FAILED` (`reason` khi đã có lộ trình); 409 `CONCURRENT_MODIFICATION`; 422 `PATH_DRAFT_EMPTY` |
| `DELETE /path-drafts/{pathId}?version=` | Staff | | 204 | 409 `CONCURRENT_MODIFICATION` |
| `GET /path-drafts` | ADMIN (tất cả), TEACHER (học viên mình phụ trách) | | 200 `DraftListItem[]` | |
| `GET /students/{studentId}/learning-paths/archived` | `requireRead` (gồm học viên chính chủ) | | 200 `PathDto[]` (mới lưu trữ trước) | 404 |

Thay đổi endpoint 001:

- `GET /learning-paths/{pathId}/revisions`: nháp → 404.
- `GET /students/{studentId}/learning-path`: không đổi (chỉ ACTIVE); `PathDto` có thêm trường nguồn ở trên. FE hiện "Lập từ kết quả test đầu vào ngày …" khi `source = 'PLACEMENT'`.

FE xử lý 404, 409 `CONCURRENT_MODIFICATION` và 409 `PATH_DRAFT_EXISTS` (sinh chen nhau) trên nháp bằng cùng thông điệp "Bản nháp vừa thay đổi, vui lòng tải lại" (P-3, M-4). Nút Duyệt vô hiệu khi còn thay đổi chưa lưu hoặc nháp rỗng; nút "Sinh bản nháp" ẩn khi lộ trình đang dùng đã lập từ lượt test gần nhất (review-U4).

## Mã lỗi mới (`ErrorCode`)

| Mã | HTTP | Thông điệp |
|---|---|---|
| `PATH_DRAFT_EXISTS` | 409 | Học viên đang có bản nháp lộ trình; xác nhận để thay bản nháp |
| `NO_PLACEMENT_RESULT` | 422 | Học viên chưa có kết quả test đầu vào đã chấm xong |
| `PATH_DRAFT_EMPTY` | 422 | Bản nháp chưa có chặng nào, chưa thể duyệt |

## Route FE

- GV `/teacher/students/:id?tab=path`, giáo vụ `/admin/students/:id?tab=path`: tab Lộ trình hiện `PathDraftPanel` phía trên lộ trình đang dùng khi có nháp.
- `/teacher/students`: nhãn "Có lộ trình chờ duyệt" (từ `GET /path-drafts`).
- Học viên `/student/learning-path`: không đổi; thêm dòng nguồn và mục "Lộ trình đã lưu trữ".
