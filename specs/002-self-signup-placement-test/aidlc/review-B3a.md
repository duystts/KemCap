# Review độc lập — B3a (U9, U10, U11) + T238/T239

Ngày: 2026-11-25 · Reviewer: aidlc-reviewer · Phạm vi: thay đổi chưa commit trên nhánh `feat/002-self-signup-placement-test`.

## Findings

Phạm vi đã đọc: code BE/FE/migration/test của U9, U10, U11, T238/T239 như danh sách của orchestrator (bỏ qua T243). Không chạy được `git diff`, nên việc "không sửa migration đã merge" chỉ xác nhận ở mức: 4 migration mới (`V202611251010/1011/1020/1030`) là file mới. Không thấy migration cũ nào trong phần git status đọc được.

| ID | Severity | Rule/requirement | Finding | Evidence (file:line) | Recommendation |
|----|----------|------------------|---------|----------------------|----------------|
| F1 | **BLOCKING (cho T238/T240, chưa được deploy)** – major | NFR-SEC-13, SEC-01 (chống dò mật khẩu), T238 "kiểm Caddy ghi đè header" | Bật `SERVER_FORWARD_HEADERS_STRATEGY=framework` thì Spring dùng `ForwardedHeaderFilter`. Filter này đọc header RFC 7239 `Forwarded: for=…` **trước** `X-Forwarded-For` để tính `getRemoteAddr()`. Caddy 2 (image `caddy:2`) chỉ bỏ qua/ghi đè `X-Forwarded-For/-Proto/-Host` của client không tin cậy; header `Forwarded` (và `X-Forwarded-Prefix`, `X-Forwarded-Port`) được chuyển nguyên xuống backend. Client gửi `Forwarded: for=<IP ngẫu nhiên>` là đổi được IP theo từng request. Như vậy vượt được rate limit đăng nhập/đăng ký theo IP. Chỉ riêng `X-Forwarded-For` thì an toàn: Caddy ghi đè và backend không publish cổng (`expose` 8080). | `deploy/docker-compose.prod.yml:39`, `deploy/docker-compose.demo.yml:56`, `deploy/Caddyfile:12-17` (không có `header_up`), `deploy/web.Dockerfile:11`, `identity/internal/web/AuthController.java:126,142` (`getRemoteAddr()`) | Trong cả hai `reverse_proxy` của Caddyfile thêm `header_up -Forwarded`, `header_up -X-Forwarded-Prefix`, `header_up -X-Forwarded-Port`. Cách khác: dùng `native` (Tomcat `RemoteIpValve`), cách này chỉ đọc `X-Forwarded-For` từ proxy nội bộ. Bổ sung vào checklist deploy của T238/T240 bước smoke: `curl -H 'Forwarded: for=1.2.3.4'` lặp lại, phải bị 429 cùng bộ đếm. Chưa sửa thì không đánh dấu T238 xong. |
| F2 | NON-BLOCKING minor | T239 "tăng `POLICY_VERSION`", FR-030 | Mặc định trong `application.yml` đã tăng lên `2026-12`. Nhưng `deploy/.env.example` vẫn `2026-11`, và `deploy.sh` copy file này thành `.env`, nên trên VPS phiên bản vẫn là `2026-11`. Kết quả: trang chính sách hiện "Phiên bản 2026-11" với nội dung mới, và người đã đồng ý bản cũ không bị hỏi lại. README cũng ghi mặc định `2026-11`. | `backend/src/main/resources/application.yml:123`, `deploy/.env.example:48`, `deploy/deploy.sh:50`, `backend/README.md:83`, `frontend/src/mocks/handlers/auth.ts:5` | Đổi `.env.example`, README và mock FE sang `2026-12`. Kiểm `.env` đang dùng trên máy deploy (nếu có). |
| F3 | NON-BLOCKING minor | T239 ("ghi nguồn CEFR-J"), RK-13, điều kiện trích dẫn ở README | Trang `/policy` không nhắc tới CEFR-J. Trích dẫn chỉ nằm trong README backend, người dùng website không thấy. Trong khi README ghi điều kiện sử dụng là "trích dẫn đúng". | `frontend/src/features/auth/PolicyPage.tsx:20-147` (không có chuỗi CEFR-J, grep `frontend/src` rỗng), `backend/README.md:104-112`, `specs/.../tasks.md:519` | Thêm mục "Nguồn dữ liệu" vào `/policy` (hoặc chân trang kết quả test) với câu trích dẫn như `README.md:108`. |
| F4 | NON-BLOCKING minor | T239 "khớp hành vi thật", Luật BVDLCN (công bố chuyển dữ liệu ra nước ngoài) | (a) Chính sách hứa xóa "các từ đã đánh dấu" và "yêu cầu tư vấn" khi xóa dữ liệu, nhưng hai loại dữ liệu này (U5/U7) chưa có bảng nào, nên lời hứa chưa được code bảo đảm. (b) Chỉ nói bản sao lưu "có thể ở ngoài Việt Nam", không nói dịch vụ email (Brevo theo plan) cũng ở nước ngoài. (c) "Máy chủ đặt tại Việt Nam" chỉ đúng nếu T240 thuê VPS ở VN. (d) Mục video chỉ nói Meet/Zoom, trong khi mặc định `VIDEO_PROVIDER=livekit` (LiveKit tự host). | `PolicyPage.tsx:52-55,92-100,123-126`; `application.yml:91`; không có `CREATE TABLE` cho attempt/consultation trong `db/migration` | Thêm vào DoD của U5/U7: listener ẩn danh xóa từ đánh dấu và yêu cầu tư vấn (kèm IT). Ghi rõ email cũng có thể xử lý ngoài VN. Xác nhận vị trí VPS khi làm T240. Viết lại câu video cho đúng cả hai adapter. |
| F5 | NON-BLOCKING minor | NFR-SEC-15 (phòng thủ nhiều lớp) | Link chỉ được kiểm `https://` và host ở lúc ghi. Lúc đọc, adapter trả nguyên giá trị trong DB, FE `window.open` và `<a href>` cũng không kiểm scheme. Hiện tại an toàn vì chỉ có một đường ghi (`ProfileService.normalizeMeetingUrl`). Nhưng nếu dữ liệu bị sửa tay hoặc có đường ghi mới thì có thể mở `javascript:`. `window.open` đã dùng `noopener,noreferrer`, đúng yêu cầu. | `scheduling/internal/video/ExternalLinkVideoRoomProvider.java:35-38`; `frontend/src/features/classroom/ClassroomPage.tsx:108`; `frontend/src/features/catalog/profiles/TeacherProfilePage.tsx:252`; `catalog/internal/profile/ProfileService.java:112-132` | FE chỉ mở/hiện link khi `url.startsWith('https://')`, nếu không thì báo lỗi. Adapter có thể lọc `.filter(u -> u.startsWith("https://"))` trước khi trả. |
| F6 | NON-BLOCKING minor | Vận hành demo (seed) | Seed backfill nhãn chạy trong `ApplicationRunner` và gọi `publish`. Nếu giáo vụ đã ngừng dùng một chủ đề seed (`ensure` không bật lại) hoặc đã sửa nội dung câu, thì `publish` ném `TEST_INVALID` và backend profile `demo-seed` không khởi động được. | `learning/internal/seed/TestDemoSeed.java:199,213,281-283`; `learning/internal/test/topic/TopicService.java:74-81` | Bọc backfill bằng try/catch và log warn. Hoặc chạy `validate` trước, có issue thì bỏ qua, không xuất bản. |
| F7 | NON-BLOCKING info | S-US4.8 AC2 (đã theo dõi ở T243) | Mỗi ghi danh phát một `TeacherReassigned`. Với AC "ba người được báo", học viên có N ghi danh sẽ nhận N thông báo. Tôi đồng ý mức **major** cho T243: AC2 chỉ đạt sau khi T243 merge. | `catalog/internal/enrollment/EnrollmentService.java:158-170` | Theo T243. |
| F8 | NON-BLOCKING info | S-US4.8 AC3, R-22 | `enrollment.teacher_id` vẫn `NOT NULL`, nên nhánh "phân công lần đầu, không cần lý do" và mệnh đề `count(teacher_id) < count(*)` của migration kiểm tra hiện chưa bao giờ chạy tới. AC3 (ghi danh tự đăng ký chưa có giáo viên) phụ thuộc U7. | `Enrollment.java:43`; `EnrollmentService.java:84-86,153-157`; `V202611251020__catalog_single_teacher_check.sql:16-18` | Khi U7 cho `teacher_id` null, thêm IT cho AC3 và cho trường hợp `create` khi các ghi danh hiện có đều null mà truyền `teacherId`. Hiện code sẽ tạo trạng thái lẫn null/không null, đúng loại vi phạm mà migration 1020 coi là lỗi. Xử lý bằng cách gán cho cả học viên giống `changeTeacherForStudent`. |
| F9 | NON-BLOCKING info | Constitution IV (test nghiệp vụ trọng yếu) | `BookingConcurrencyIT.studentCannotHoldOverlappingSessionsAcrossEnrollments` nay dùng cùng một giáo viên, nên `SLOT_TAKEN` có thể đến từ trùng lịch giáo viên. Test không còn tách riêng luật chống trùng lịch của học viên. Theo bất biến R-22 thì hai luật này gần như trùng nhau, nên chấp nhận được. | `backend/src/test/java/com/englishplatform/scheduling/BookingConcurrencyIT.java:61-73` | Ghi chú trong test rằng luật học viên được phủ gián tiếp, hoặc giữ một unit test riêng cho truy vấn chồng lịch của học viên. |

**Các điểm đã kiểm và đạt (không có finding):**
- Phân quyền endpoint mới:
  - `GET /test-topics` cho A, T, OT, G; 403 cho S, OS, P.
  - `POST/PATCH /test-topics` chỉ A.
  - `PUT /students/{id}/teacher` chỉ A.
  - `PUT /teachers/{id}/meeting-url`: A và T chính mình; OT 404; S, OS 403. P và G được mirror sang (`AuthorizationMatrixIT.java:182,193-208,288-319,547-553`). Test `everyRowCoversEveryActor` bảo đảm đủ 7 actor.
- Khóa một giáo viên: `insertIfMissing … on conflict do nothing` rồi `PESSIMISTIC_WRITE` trên `student_profile` (`StudentProfileRepository.java:18-32`). Cả `create` lẫn `changeTeacherForStudent` đều khóa trước khi đọc (`EnrollmentService.java:74-75,142-143`). Thứ tự khóa không tạo vòng với booking. Hai IT chạy song song 5 vòng (`SingleTeacherIT.java:251-330`).
- `meetingUrl` chỉ trả qua `GET/PUT /teachers/{id}/profile` (A và chính giáo viên) và qua `join` sau khi kiểm người tham gia và khung giờ (`JoinService.java:46-56`). Thiếu link thì giao dịch rollback (`MEETING_URL_MISSING` 409).
- Nhãn câu hỏi không lọt vào đề cho người làm: `getLevel/getKnowledge/getTopicIds` chỉ dùng ở `AuthoringView`, `TestValidator` và `TestVersion.copyTo`.
- Ranh giới module: scheduling chỉ dùng `catalog.TeacherDirectory` (public API). Catalog không import scheduling/learning, nên không có vòng phụ thuộc. Topic/vocab nằm trong `learning.internal`, FK chỉ trong module.
- Migration 1020 chỉ `RAISE EXCEPTION`, không sửa dữ liệu. Seed demo hiện tại (mỗi học viên một ghi danh) không vi phạm.
- Tên chủ đề render qua React (escape sẵn), không có `dangerouslySetInnerHTML`.

### Coverage acceptance criteria

| Story | AC | Kết quả | Bằng chứng |
|-------|----|---------|-----------|
| S-US2.15 | 1 lưu nhãn cùng nháp | Đạt | `TestAuthoringService.java:199`, `TestTopicIT.draftStoresAndReturnsLabels` |
| S-US2.15 | 2 chặn xuất bản PLACEMENT/BOTH thiếu nhãn, chỉ đúng câu | Đạt | `TestValidator.java:98-115`, `TestValidatorTest.java:297-337` |
| S-US2.15 | 3 TEACHING vẫn xuất bản | Đạt | `TestValidatorTest.teachingDoesNotRequireLabels`, `TestTopicIT.placementWithoutLabelsCannotBePublishedButTeachingCan` (lưu ý: chủ đề ngừng dùng vẫn chặn TEACHING, deviation đã biết) |
| S-US2.15 | 4 thanh tổng theo mức và chủ đề | Đạt | `frontend/src/features/tests/authoring/SkillTotalsBar.tsx:14-46` |
| S-US2.16 | 1–4 | Đạt | `TopicController.java:24-53` (không có DELETE), unique `lower(name)` (`V202611251010…sql:20`), FE lọc `active` (`QuestionEditors.tsx:165,259-266`), `TestTopicIT` |
| S-US4.8 | 1 ghi danh mới nhận GV hiện tại | Một phần | Phần giáo vụ: Đạt (`EnrollmentService.java:74-86`, `CreateEnrollmentDialog.tsx:63-64,181`). Phần học viên tự ghi danh: chờ U7 |
| S-US4.8 | 2 đổi cả học viên, lịch sử, hủy buổi, báo ba người | Một phần | Đổi, lịch sử, hủy hệ thống: Đạt (`SingleTeacherIT.java:161-216`). Thông báo: chờ T243 (F7) |
| S-US4.8 | 3 phân công lần đầu cho ghi danh tự đăng ký | Một phần | Chưa kiểm được vì phụ thuộc U7 (F8) |
| S-001.12 | 1–4 | Đạt | `ProfileService.java:100-132`, `ExternalLinkVideoRoomProvider.java`, `ClassroomPage.tsx:100-108`, `JoinExternalLinkIT` (3 test) |

**Verdict đề xuất: PASS_WITH_NOTES**

U9, U10 và U11 đạt các yêu cầu bảo mật chính: phân quyền đủ 7 actor có test, khóa bi quan chống gán hai giáo viên có IT song song, link phòng họp chỉ lộ cho đúng người trong khung giờ, nhãn không lọt vào đề, không vi phạm ranh giới module. Các AC còn "Một phần" đều chờ T243 hoặc U7 đã được theo dõi. Riêng F1 là lỗ hổng thật của cấu hình T238: `framework` cộng với Caddy mặc định vẫn cho client giả IP qua header `Forwarded`, vượt được rate limit đăng nhập. F1 phải được sửa trong `deploy/Caddyfile` (hoặc chuyển sang `native`) trước khi đánh dấu T238 xong hoặc deploy VPS (T240). Nếu orchestrator coi T238 là một phần bắt buộc của B3a thì verdict là FAIL cho tới khi sửa F1. F2–F4 nên sửa cùng đợt T239.


## Xử lý sau review (2026-11-25)

| ID | Xử lý |
|---|---|
| F1 | **Đã sửa**: `deploy/Caddyfile` thêm `header_up -Forwarded`, `-X-Forwarded-Prefix`, `-X-Forwarded-Port`, `-X-Real-IP` cho cả hai `reverse_proxy`; `caddy validate` → Valid configuration. Smoke khi deploy (T240): gửi `Forwarded: for=1.2.3.4` và `X-Forwarded-For: 1.2.3.4` qua domain thật, 6 lần đăng ký → lần 6 vẫn 429 (không giả IP được). IT phía backend của T238 vẫn mở |
| F2 | **Đã sửa**: `deploy/.env.example` `POLICY_VERSION=2026-12` |
| F3 | **Đã sửa**: trang `/policy` thêm mục "Nguồn dữ liệu tham khảo" ghi nguồn CEFR-J |
| F4 | **Đã sửa một phần**: thêm email có thể ở ngoài Việt Nam, thêm phòng học tích hợp (LiveKit). Dữ liệu "từ đã đánh dấu", "yêu cầu tư vấn" sẽ có khi U5/U7 xong — kiểm lại trước deploy; câu "máy chủ tại Việt Nam" đúng với quyết định VPS Việt Nam (T240) |
| F5 | **Đã sửa**: FE kiểm lại `https://` lúc đọc ở `ClassroomPage` (nút mở phòng) và `TeacherProfilePage` (link) |
| F6 | Chuyển P2 (Polish): seed gắn nhãn bù có thể làm backend `demo-seed` không khởi động khi giáo vụ đã sửa/ngừng chủ đề seed |
| F7 | Đang làm (T243) |
| F8 | Giao U7: IT cho AC3 của S-US4.8 và nhánh phân công lần đầu khi `teacher_id` nullable |
| F9 | Ghi nhận; ràng buộc chống trùng lịch học viên vẫn do exclusion constraint DB (001) đảm bảo |

Kiểm sau sửa: FE `npm run lint` exit 0, `prettier --check` sạch, Vitest classroom/profiles/auth 31/31.

**Verdict cuối**: PASS_WITH_NOTES (U9, U10, U11).
