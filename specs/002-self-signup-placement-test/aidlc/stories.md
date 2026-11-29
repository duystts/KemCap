# User Stories & Personas — Tự đăng ký, test thử trình độ và công cụ soạn bài kiểm tra (002-self-signup-placement-test)

**Nguồn**: spec.md của feature 002 (Clarifications Session 2026-11-19, User Scenarios, Edge Cases, Functional Requirements FR-S01..FR-S28, Key Entities, Assumptions) và `.specify/memory/constitution.md` (v1.0.1). Tham khảo thêm `aidlc/reverse-engineering.md` để ghi chú rủi ro thực thi. File này BỔ SUNG chứ không thay thế spec.md. Nếu có mâu thuẫn, spec.md và constitution được ưu tiên.

**Ngày viết**: 2026-11-19

**Quy ước**:
- ID story: `S-US<x>.<n>`, trong đó `x` là số User Story trong spec 002 và `n` là thứ tự story con. Story xuyên suốt (không thuộc riêng một US) dùng `S-X.<n>`.
- Ưu tiên: kế thừa ưu tiên của User Story trong spec (US1–US3: P1, US4: P2, US5: P3). Story xuyên suốt lấy ưu tiên P1.
- Phân quyền trong mọi story MUST được kiểm tra ở backend (constitution V, FR-S27). "Chỉ thấy/không thấy" trong acceptance nghĩa là API cũng từ chối, không chỉ giao diện ẩn.
- Thời gian lưu UTC, hiển thị theo múi giờ người xem (constitution, Ràng buộc công nghệ).
- Ký hiệu *(giả định)*: chi tiết spec chưa nói rõ, story tạm hiểu theo cách hợp lý nhất và đã ghi vào mục "Mâu thuẫn / chỗ thiếu trong spec" để xác nhận. *(xem M-x)*: acceptance phụ thuộc một điểm cần làm rõ.
- Persona của feature 001 (Giáo vụ, Giáo viên, Học viên) vẫn còn nguyên. Feature này tách học viên thành ba persona theo trạng thái tài khoản; spec khẳng định "học viên tiềm năng là một trạng thái của tài khoản học viên, không phải vai trò mới" (Assumptions), nên phân quyền vẫn theo 3 vai trò của 001.

---

## Personas

### P1 — Người ngoài / Học viên tiềm năng (tự đăng ký, từ 16 tuổi)
- **Mục tiêu**: tự tạo tài khoản không cần chờ giáo vụ; biết trình độ tiếng Anh của mình theo từng kỹ năng trước khi bỏ tiền; quyết định xin tư vấn hoặc đăng ký gói học luôn.
- **Nỗi đau hiện tại**: muốn thử trước nhưng không có cách nào ngoài liên hệ trung tâm để được giáo vụ cấp tài khoản; không có thước đo khách quan để chọn gói học.
- **Tần suất dùng / thiết bị**: vài lần trong giai đoạn tìm hiểu (đăng ký, làm test 1 lần, xem kết quả, gửi yêu cầu); điện thoại hoặc máy tính qua trình duyệt; cần loa/tai nghe cho phần nghe.
- **Quyền truy cập dữ liệu** (constitution V, FR-S05, FR-S27):
  - Trước khi xác thực email: không đăng nhập được, không truy cập dữ liệu nào (FR-S02).
  - Sau khi xác thực ("Học viên tiềm năng"): đọc/ghi hồ sơ cá nhân của mình; làm bài test đầu vào công khai; đọc lượt làm, câu trả lời và kết quả của chính mình (không thấy đáp án đúng, FR-S20); gửi và xem yêu cầu tư vấn của mình; xem gói đang mở bán; tạo và tự hủy ghi danh tự đăng ký của mình khi chưa thanh toán; thực hiện quyền dữ liệu cá nhân (FR-031 của 001).
  - Không được: đặt lịch; xem dữ liệu của người khác; xem đáp án đúng hoặc hướng dẫn chấm của bài test đầu vào; dùng chức năng học tập của học viên đang học (lộ trình, bài tập, đặt buổi).

### P2 — Học viên tiềm năng dưới 16 tuổi (và cha mẹ/người giám hộ dùng chung tài khoản)
- **Mục tiêu**: giống P1, nhưng chỉ dùng được sau khi trung tâm có đồng ý của cha mẹ/người giám hộ.
- **Nỗi đau hiện tại**: không biết vì sao tài khoản chưa dùng được và phải làm gì tiếp; phụ huynh không biết trung tâm cần gì.
- **Tần suất dùng / thiết bị**: đăng ký một lần, đăng nhập vài lần để xem tình trạng; thường dùng điện thoại hoặc máy của phụ huynh.
- **Quyền truy cập dữ liệu** (FR-S04, FR-030 của 001):
  - Trạng thái "Chờ đồng ý người giám hộ": đăng nhập chỉ thấy thông báo hướng dẫn; không làm test, không gửi yêu cầu tư vấn, không đăng ký gói, không gửi yêu cầu nào khác.
  - Sau khi giáo vụ ghi nhận đồng ý: chuyển thành P1 với đầy đủ quyền của P1.
  - Phụ huynh không có tài khoản riêng (giữ quy tắc của 001).

### P3 — Học viên đang học
- **Mục tiêu**: làm lại test thử để tự kiểm tra trình độ; làm các bài kiểm tra giáo viên giao, biết điểm và nhận xét; thấy kết quả trong trang tiến bộ.
- **Nỗi đau hiện tại**: bài tập hiện chỉ là văn bản gắn với phiếu buổi học (FR-020 của 001), không có bài kiểm tra nhiều câu có chấm tự động, không có bài nghe.
- **Tần suất dùng / thiết bị**: test thử tối đa mỗi 30 ngày; bài được giao theo nhịp giáo viên (vài lần mỗi tháng); máy tính hoặc điện thoại.
- **Quyền truy cập dữ liệu** (FR-S15, FR-S25..S27):
  - Giữ toàn bộ quyền của học viên trong 001.
  - Thêm: làm bài test đầu vào công khai; làm bài được giao; xem kết quả, điểm, nhận xét và (nếu người giao cho phép) đáp án đúng của bài được giao.
  - Không được: xem bài làm hay kết quả của học viên khác; xem đáp án đúng của bài test đầu vào; xem đáp án hoặc hướng dẫn chấm khi lượt làm còn mở.

### P4 — Giáo vụ (người quản lý web)
- **Mục tiêu**: có một kênh tuyển sinh tự phục vụ; tự soạn và sửa đề không cần lập trình viên; nắm danh sách người tự đăng ký, kết quả test, yêu cầu tư vấn và ghi danh mới để liên hệ kịp thời; ghi nhận đồng ý người giám hộ cho người dưới 16 tuổi.
- **Nỗi đau hiện tại**: phải tạo tay từng tài khoản; không có công cụ soạn đề; không có chỗ tập trung các yêu cầu tư vấn; làm test trình độ thủ công.
- **Tần suất dùng / thiết bị**: hằng ngày, chủ yếu máy tính.
- **Quyền truy cập dữ liệu** (FR-S04, FR-S06, FR-S07, FR-S15, FR-S18, FR-S21..S25):
  - Đọc/ghi: thư viện chung bài kiểm tra (tạo, sửa, nhân bản, xuất bản, gỡ xuất bản; không xóa vĩnh viễn bài đã có lượt làm); chọn bài test đầu vào công khai; bảng ngưỡng CEFR; cho phép làm lại sớm; chấm câu tự luận bài test đầu vào và giao giáo viên chấm; xử lý yêu cầu tư vấn; cờ "mở bán cho tự đăng ký" của gói; nội dung hướng dẫn thanh toán; phân công giáo viên cho ghi danh tự đăng ký; ghi nhận đồng ý người giám hộ; giao bài cho bất kỳ học viên nào.
  - Đọc: danh sách học viên theo nguồn và trạng thái, kết quả test, yêu cầu tư vấn, ghi danh của từng người.
  - Không được: xem mật khẩu; xóa cứng hồ sơ (trừ ẩn danh hóa hợp lệ, FR-031 của 001).

### P5 — Giáo viên
- **Mục tiêu**: dùng chung công cụ soạn đề để kiểm tra học viên mình phụ trách; giao bài có hạn, chấm câu tự luận nhanh; xem kết quả test thử của học viên mới được phân công để biết điểm xuất phát.
- **Nỗi đau hiện tại**: không có bài kiểm tra nhiều câu, tự chấm, có phần nghe; kết quả kiểm tra rải rác.
- **Tần suất dùng / thiết bị**: vài lần mỗi tuần; máy tính.
- **Quyền truy cập dữ liệu** (FR-S07, FR-S18, FR-S19, FR-S25..S27):
  - Đọc/ghi: bài kiểm tra riêng do mình tạo; giao bài (đã xuất bản, mục đích Dạy học hoặc Cả hai) cho học viên mình phụ trách; chấm câu tự luận của bài mình giao và của bài test đầu vào được giáo vụ giao chấm.
  - Đọc: mọi bài đã xuất bản trong thư viện chung; kết quả test thử và bài làm của học viên mình phụ trách.
  - Không được: giao bài hoặc xem kết quả của học viên không phụ trách; đặt bài test đầu vào công khai; xem bài test đầu vào không được giao chấm.

### Tác nhân hệ thống (không phải persona)
- **Hệ thống (tác vụ tự động)**: gửi email xác thực; giới hạn tần suất; tự nộp lượt làm khi hết giờ; tự chấm câu trắc nghiệm; quy đổi CEFR và thang 0–10; gửi thông báo cho giáo vụ, giáo viên, học viên. Được dùng làm chủ ngữ trong một số acceptance.

---

## Story map

**Tổng số**: 47 story. US1: 9 · US2: 14 · US3: 10 · US4: 7 · US5: 5 · Xuyên suốt: 2.

| Epic / User story spec | Story con (INVEST) | Persona | Ưu tiên | Unit (điền sau) |
|------------------------|--------------------|---------|---------|-----------------|
| US1 — Tự tạo tài khoản và xác thực email (P1) | S-US1.1 Điền form đăng ký và đồng ý điều khoản | P1, P2 | P1 | |
| | S-US1.2 Xác thực email bằng link dùng một lần | P1, P2 | P1 | |
| | S-US1.3 Gửi lại email xác thực | P1, P2 | P1 | |
| | S-US1.4 Phản hồi đăng ký không tiết lộ email đã tồn tại | P1 | P1 | |
| | S-US1.5 Giới hạn tần suất đăng ký và gửi lại | Hệ thống, P1 | P1 | |
| | S-US1.6 Người dưới 16 tuổi chờ đồng ý người giám hộ | P2 | P1 | |
| | S-US1.7 Giáo vụ ghi nhận đồng ý người giám hộ cho tài khoản tự đăng ký | P4 | P1 | |
| | S-US1.8 Trang chào và phạm vi chức năng của học viên tiềm năng | P1 | P1 | |
| | S-US1.9 Giáo vụ xem và lọc học viên theo nguồn, trạng thái | P4 | P1 | |
| US2 — Công cụ soạn bài kiểm tra (P1) | S-US2.1 Thư viện bài kiểm tra và tạo bài mới | P4, P5 | P1 | |
| | S-US2.2 Câu trắc nghiệm một đáp án | P4, P5 | P1 | |
| | S-US2.3 Câu trắc nghiệm nhiều đáp án | P4, P5 | P1 | |
| | S-US2.4 Câu tự luận | P4, P5 | P1 | |
| | S-US2.5 Nhóm câu nghe và tải tệp âm thanh | P4, P5 | P1 | |
| | S-US2.6 Nhóm câu đọc | P4, P5 | P1 | |
| | S-US2.7 Thao tác soạn nhanh (kéo thả, nhân bản câu, xóa có hoàn tác, tự lưu, tổng điểm theo kỹ năng) | P4, P5 | P1 | |
| | S-US2.8 Xem trước như người làm bài | P4, P5 | P1 | |
| | S-US2.9 Kiểm lỗi và xuất bản | P4, P5 | P1 | |
| | S-US2.10 Nhân bản cả bài | P4, P5 | P1 | |
| | S-US2.11 Phiên bản mới khi sửa bài đã có lượt làm | P4, P5 | P1 | |
| | S-US2.12 Gỡ xuất bản, không xóa bài đã có lượt làm | P4 | P1 | |
| | S-US2.13 Bảng ngưỡng CEFR của bài test đầu vào | P4 | P1 | |
| | S-US2.14 Đặt bài test đầu vào công khai | P4 | P1 | |
| US3 — Làm test thử và xem trình độ sơ bộ (P1) | S-US3.1 Mở mục test thử và bắt đầu lượt làm | P1, P3 | P1 | |
| | S-US3.2 Lưu câu trả lời liên tục, đồng hồ phía hệ thống | P1, P3 | P1 | |
| | S-US3.3 Tự nộp khi hết giờ | Hệ thống | P1 | |
| | S-US3.4 Nghe đoạn âm thanh và báo lỗi âm thanh | P1, P3 | P1 | |
| | S-US3.5 Chấm tự động và kết quả CEFR theo kỹ năng | Hệ thống, P1, P3 | P1 | |
| | S-US3.6 Chấm câu tự luận của bài test đầu vào | P4, P5 | P1 | |
| | S-US3.7 Giáo vụ giao giáo viên chấm bài test đầu vào | P4 | P1 | |
| | S-US3.8 Thời hạn làm lại và cho làm lại sớm | P1, P3, P4 | P1 | |
| | S-US3.9 Ghi kết quả test thử vào hồ sơ năng lực | Hệ thống, P5, P4 | P1 | |
| | S-US3.10 Học viên đang học làm test thử | P3 | P1 | |
| US4 — Sau test: tư vấn hoặc đăng ký học (P2) | S-US4.1 Gửi yêu cầu tư vấn | P1 | P2 | |
| | S-US4.2 Giáo vụ xử lý yêu cầu tư vấn | P4 | P2 | |
| | S-US4.3 Giáo vụ đánh dấu gói mở bán cho tự đăng ký | P4 | P2 | |
| | S-US4.4 Học viên tiềm năng tự đăng ký gói học | P1 | P2 | |
| | S-US4.5 Hướng dẫn thanh toán thủ công do giáo vụ cấu hình | P4, P1 | P2 | |
| | S-US4.6 Giáo vụ phân công giáo viên và kích hoạt ghi danh tự đăng ký | P4 | P2 | |
| | S-US4.7 Học viên tự hủy ghi danh chưa thanh toán | P1 | P2 | |
| US5 — Bài kiểm tra trong dạy học (P3) | S-US5.1 Giáo viên soạn bài riêng | P5 | P3 | |
| | S-US5.2 Giao bài kiểm tra cho học viên | P5, P4 | P3 | |
| | S-US5.3 Học viên làm bài được giao, nộp trễ | P3 | P3 | |
| | S-US5.4 Chấm tự luận và quy điểm 0–10 | P5, Hệ thống | P3 | |
| | S-US5.5 Xem kết quả và trang tiến bộ | P3, P5 | P3 | |
| Xuyên suốt | S-X.1 Phân quyền và che đáp án | P1–P5 | P1 | |
| | S-X.2 Ẩn danh hóa dữ liệu mới | P4, Hệ thống | P1 | |

---

## Stories chi tiết

### US1 — Người ngoài tự tạo tài khoản và xác thực email (P1)

#### S-US1.1 — Điền form đăng ký và đồng ý điều khoản
**As a** người ngoài (P1, P2) **I want** tự đăng ký bằng họ tên, email, ngày sinh, mật khẩu và đồng ý điều khoản cùng chính sách dữ liệu **so that** tôi có tài khoản mà không phải chờ giáo vụ cấp.

**Acceptance (Given/When/Then)**:
1. Given email chưa có trong hệ thống, When người dùng điền đủ họ tên, email, ngày sinh, mật khẩu hợp lệ, tích đồng ý và gửi, Then tài khoản học viên được tạo với nguồn "Tự đăng ký", trạng thái "Chờ xác thực email", email xác thực được gửi, và người dùng chưa đăng nhập được.
2. Given form đăng ký, When người dùng bỏ trống số điện thoại, Then vẫn đăng ký được (số điện thoại không bắt buộc).
3. Given người dùng chưa tích đồng ý điều khoản và chính sách dữ liệu, When gửi, Then hệ thống không tạo tài khoản và chỉ rõ ô cần tích.
4. Given đăng ký thành công, When kiểm tra dữ liệu lưu, Then có bản ghi đồng ý gồm phiên bản chính sách và thời điểm đồng ý (như FR-030 của 001), và mật khẩu chỉ ở dạng băm (constitution V).
5. Given mật khẩu không đạt chính sách mật khẩu hiện hành, When gửi, Then hệ thống từ chối và nêu yêu cầu mật khẩu.
6. Given giáo vụ vẫn tạo/mời tài khoản học viên như 001, When người được mời chấp nhận lời mời, Then luồng mời hoạt động như cũ (FR-002 của 001 đã sửa theo FR-S01).

**Truy vết**: FR-S01, US1 (Acceptance 1), FR-030 và FR-002 (001)

#### S-US1.2 — Xác thực email bằng link dùng một lần
**As a** người vừa đăng ký **I want** bấm link trong email để kích hoạt tài khoản **so that** tôi đăng nhập được.

**Acceptance (Given/When/Then)**:
1. Given tài khoản "Chờ xác thực email" từ 16 tuổi trở lên, When bấm link còn hạn (dưới 24 giờ), Then tài khoản chuyển "Học viên tiềm năng" và người dùng đăng nhập được.
2. Given link đã dùng một lần, When bấm lại, Then hệ thống báo link không còn hiệu lực và cho phép gửi lại email xác thực (S-US1.3).
3. Given link đã quá 24 giờ, When bấm, Then hệ thống báo link hết hạn và cho phép gửi lại.
4. Given đã có link mới được gửi, When bấm link cũ, Then link cũ không còn hiệu lực.
5. Given tài khoản chưa xác thực, When đăng nhập bằng đúng email và mật khẩu, Then bị từ chối (không vào được hệ thống).
6. Given người đăng ký dưới 16 tuổi, When bấm link còn hạn, Then tài khoản chuyển "Chờ đồng ý người giám hộ" (S-US1.6), không phải "Học viên tiềm năng".

**Truy vết**: FR-S02, FR-S04, FR-S05, US1 (Acceptance 2, 3)

#### S-US1.3 — Gửi lại email xác thực
**As a** người chưa nhận được hoặc đã làm mất email xác thực **I want** yêu cầu gửi lại link **so that** tôi vẫn kích hoạt được tài khoản.

**Acceptance (Given/When/Then)**:
1. Given tài khoản "Chờ xác thực email", When người dùng yêu cầu gửi lại, Then một link mới (hạn 24 giờ) được gửi và mọi link cũ mất hiệu lực.
2. Given người dùng đăng ký lại bằng cùng email của tài khoản chưa xác thực, When gửi form, Then hệ thống không tạo tài khoản trùng và gửi link mới cho tài khoản hiện có. *(xem M-5: dữ liệu mới khai có ghi đè dữ liệu cũ hay không)*
3. Given yêu cầu gửi lại với email không tồn tại hoặc đã xác thực, When gửi, Then phản hồi trên màn hình giống hệt trường hợp tài khoản chưa xác thực (FR-S03).

**Truy vết**: FR-S02, FR-S03, US1 (Acceptance 3), Edge Case "Đăng ký nhưng không bao giờ xác thực"

#### S-US1.4 — Phản hồi đăng ký không tiết lộ email đã tồn tại
**As a** chủ một tài khoản đã có **I want** hệ thống không cho người lạ biết email của tôi đã đăng ký **so that** thông tin của tôi không bị dò.

**Acceptance (Given/When/Then)**:
1. Given email đã thuộc một tài khoản (giáo vụ tạo hoặc tự đăng ký, đã xác thực), When ai đó đăng ký bằng email đó, Then không tạo tài khoản mới, và màn hình hiện cùng một thông báo chung như khi đăng ký thành công, kèm gợi ý đăng nhập hoặc quên mật khẩu.
2. Given hai yêu cầu đăng ký hợp lệ về định dạng (một email mới, một email đã tồn tại), When so sánh phản hồi, Then nội dung và mã phản hồi giống nhau.
3. Given email sai định dạng hoặc thiếu trường bắt buộc, When gửi, Then hệ thống được phép báo lỗi nhập liệu cụ thể (ngoại lệ chỉ áp dụng cho lỗi định dạng).
4. Given hai yêu cầu đăng ký đồng thời cùng một email mới, When cả hai được xử lý, Then chỉ có một tài khoản được tạo và cả hai nhận phản hồi chung.

**Truy vết**: FR-S03, US1 (Acceptance 4), Edge Case "đăng ký liên tục từ cùng một nguồn"

#### S-US1.5 — Giới hạn tần suất đăng ký và gửi lại email xác thực
**As a** trung tâm **I want** giới hạn số lần đăng ký và gửi lại email theo nguồn truy cập và theo email **so that** bot không lạm dụng được hệ thống và kênh email (không dùng CAPTCHA trả phí).

**Acceptance (Given/When/Then)**:
1. Given một nguồn truy cập đã vượt số lần đăng ký cho phép trong khoảng thời gian cấu hình, When gửi thêm yêu cầu đăng ký, Then yêu cầu bị từ chối với thông báo thử lại sau, và không có tài khoản hay email nào được tạo/gửi.
2. Given một email đã vượt số lần gửi lại cho phép, When yêu cầu gửi lại, Then không có email mới được gửi.
3. Given giới hạn theo email bị vượt, When phản hồi được trả, Then phản hồi không tiết lộ email có tồn tại hay không. *(giả định: thông báo "thử lại sau" giống nhau cho email có và không có tài khoản)*
4. Given đã hết khoảng thời gian giới hạn, When gửi lại yêu cầu, Then yêu cầu được xử lý bình thường.

**Truy vết**: FR-S03, Edge Cases "bấm gửi lại liên tục" và "nhiều đăng ký từ cùng một nguồn", Assumptions (không CAPTCHA, chi phí 0 đồng)

#### S-US1.6 — Người dưới 16 tuổi chờ đồng ý người giám hộ
**As a** học viên tiềm năng dưới 16 tuổi (P2) **I want** biết rõ tài khoản của tôi đang chờ gì **so that** tôi và phụ huynh biết bước tiếp theo.

**Acceptance (Given/When/Then)**:
1. Given ngày sinh khai cho thấy dưới 16 tuổi tại thời điểm đăng ký, When gửi đăng ký, Then tài khoản được tạo, email xác thực được gửi, và sau khi xác thực, tài khoản ở trạng thái "Chờ đồng ý người giám hộ". *(xem M-6)*
2. Given tài khoản "Chờ đồng ý người giám hộ", When đăng nhập, Then người dùng chỉ thấy thông báo hướng dẫn (trung tâm sẽ liên hệ phụ huynh).
3. Given tài khoản "Chờ đồng ý người giám hộ", When cố mở test thử, gửi yêu cầu tư vấn, đăng ký gói hoặc gửi yêu cầu khác (qua giao diện hoặc gọi thẳng API), Then hệ thống từ chối.
4. Given tài khoản chuyển sang "Chờ đồng ý người giám hộ", When sự kiện xảy ra, Then giáo vụ nhận thông báo và tài khoản xuất hiện trong danh sách chờ (S-US1.7).

**Truy vết**: FR-S04, US1 (Acceptance 5), Clarifications 2026-11-19 (Q4), FR-030 (001)

#### S-US1.7 — Giáo vụ ghi nhận đồng ý người giám hộ cho tài khoản tự đăng ký
**As a** giáo vụ **I want** xem danh sách tài khoản tự đăng ký đang chờ đồng ý người giám hộ và ghi nhận đồng ý **so that** người học nhỏ tuổi được dùng hệ thống hợp pháp.

**Acceptance (Given/When/Then)**:
1. Given có tài khoản tự đăng ký "Chờ đồng ý người giám hộ", When giáo vụ mở danh sách chờ, Then thấy tài khoản đó cùng họ tên, email, ngày sinh, ngày đăng ký.
2. Given giáo vụ đã liên hệ phụ huynh, When ghi nhận đồng ý với đủ thông tin như FR-030 của 001, Then tài khoản chuyển "Học viên tiềm năng" và người dùng nhận email báo đã dùng được.
3. Given tài khoản tự đăng ký đã có mật khẩu và đã xác thực email, When ghi nhận đồng ý, Then hệ thống không gửi lời mời đặt mật khẩu như luồng giáo vụ tạo (người dùng đăng nhập bằng mật khẩu đã đặt).
4. Given thiếu thông tin bắt buộc của đồng ý người giám hộ, When lưu, Then hệ thống từ chối và chỉ rõ trường thiếu.

**Truy vết**: FR-S04, FR-S06, FR-030 (001). Ghi chú thực thi: reverse-engineering §9.2 (luồng ghi đồng ý hiện gắn với luồng mời).

#### S-US1.8 — Trang chào và phạm vi chức năng của học viên tiềm năng
**As a** học viên tiềm năng **I want** một trang chào chỉ ra những việc tôi làm được (test thử, xem kết quả, xin tư vấn, đăng ký gói) **so that** tôi biết bắt đầu từ đâu.

**Acceptance (Given/When/Then)**:
1. Given tài khoản "Học viên tiềm năng" đăng nhập, When vào hệ thống, Then thấy trang chào với lối vào: test thử trình độ, kết quả test của mình, yêu cầu tư vấn, đăng ký gói học, hồ sơ cá nhân, quyền dữ liệu cá nhân.
2. Given học viên tiềm năng, When cố đặt lịch hoặc mở chức năng của học viên đang học (lộ trình, bài tập, buổi học), qua giao diện hoặc gọi thẳng API, Then hệ thống từ chối.
3. Given học viên tiềm năng, When truy vấn dữ liệu của người khác, Then hệ thống từ chối.
4. Given học viên có ghi danh đầu tiên chuyển sang trạng thái học viên đang học, When đăng nhập lại, Then thấy giao diện học viên của 001. *(xem M-1: "ghi danh đầu tiên" là lúc tạo hay lúc "Đang dùng")*

**Truy vết**: FR-S05, US1 (mô tả: "chưa có ghi danh, chưa có giáo viên phụ trách, chưa đặt lịch được"), FR-S27

#### S-US1.9 — Giáo vụ xem và lọc học viên theo nguồn và trạng thái
**As a** giáo vụ **I want** lọc học viên theo nguồn và trạng thái, mở hồ sơ thấy kết quả test, yêu cầu tư vấn và ghi danh **so that** tôi chăm sóc người tự đăng ký đúng lúc.

**Acceptance (Given/When/Then)**:
1. Given có học viên tự đăng ký và học viên do giáo vụ tạo, When lọc theo nguồn "Tự đăng ký" hoặc "Giáo vụ tạo", Then danh sách chỉ hiện đúng nhóm.
2. Given có học viên ở nhiều trạng thái, When lọc theo trạng thái (Chờ xác thực, Chờ đồng ý người giám hộ, Tiềm năng, Đang học…), Then danh sách chỉ hiện đúng trạng thái.
3. Given một học viên tự đăng ký, When giáo vụ mở hồ sơ, Then thấy các lượt test thử và kết quả, yêu cầu tư vấn, ghi danh của người đó.
4. Given một email đã thuộc tài khoản tự đăng ký, When giáo vụ cố tạo tài khoản mới với email đó, Then hệ thống báo email đã tồn tại và mở hồ sơ hiện có thay vì tạo mới.

**Truy vết**: FR-S06, Edge Case "Giáo vụ tạo tài khoản cho người đã tự đăng ký"

---

### US2 — Giáo vụ soạn bài kiểm tra bằng công cụ thân thiện (P1)

#### S-US2.1 — Thư viện bài kiểm tra và tạo bài mới
**As a** giáo vụ **I want** mở thư viện chung, tạo bài mới với tên, mô tả/hướng dẫn, thời gian làm bài và mục đích **so that** trung tâm tự có đề mà không cần lập trình viên.

**Acceptance (Given/When/Then)**:
1. Given giáo vụ mở thư viện, When xem danh sách, Then thấy các bài với tên, mục đích (Test đầu vào / Dạy học / Cả hai), trạng thái (Nháp / Đã xuất bản / Gỡ xuất bản), phiên bản, và lọc được theo mục đích và trạng thái. *(giả định: có lọc; spec chỉ yêu cầu thư viện)*
2. Given giáo vụ bấm tạo bài, When nhập tên, mô tả, thời gian làm bài (phút) và mục đích, Then bài được lưu ở trạng thái "Nháp".
3. Given bài có mục đích Dạy học, When để trống thời gian làm bài, Then vẫn lưu được (thời gian là tùy chọn với bài dạy học).
4. Given bài có các phần, When người soạn thêm/sắp xếp phần và câu, Then thứ tự được lưu đúng như hiển thị.

**Truy vết**: FR-S07, FR-S08, US2 (mô tả)

#### S-US2.2 — Câu trắc nghiệm một đáp án
**As a** người soạn đề **I want** thêm câu trắc nghiệm một đáp án với 2–6 lựa chọn **so that** hệ thống tự chấm được.

**Acceptance (Given/When/Then)**:
1. Given bài nháp, When thêm câu một đáp án với 2–6 lựa chọn, đánh dấu đúng một đáp án, gắn kỹ năng và điểm dương, Then câu được lưu.
2. Given câu chưa đánh dấu đáp án đúng, When lưu hoặc kiểm lỗi, Then hệ thống chỉ rõ câu bị thiếu.
3. Given đã có 6 lựa chọn, When thêm lựa chọn thứ 7, Then hệ thống không cho thêm. Given chỉ có 1 lựa chọn, Then câu không hợp lệ.
4. Given câu có giải thích đáp án (tùy chọn), When lưu, Then giải thích được lưu cùng câu.
5. Given câu đã lưu, When người làm chọn đúng đáp án, Then được đủ điểm; chọn sai hoặc bỏ trống được 0 (chấm theo FR-S10).

**Truy vết**: FR-S09(a), FR-S10, US2 (Acceptance 1)

#### S-US2.3 — Câu trắc nghiệm nhiều đáp án
**As a** người soạn đề **I want** thêm câu nhiều đáp án với 2–8 lựa chọn **so that** kiểm tra được câu có hơn một đáp án đúng.

**Acceptance (Given/When/Then)**:
1. Given bài nháp, When thêm câu nhiều đáp án với 2–8 lựa chọn và đánh dấu từ 1 đáp án đúng trở lên, Then câu được lưu.
2. Given câu chưa có đáp án đúng nào, When kiểm lỗi, Then hệ thống chỉ rõ câu bị thiếu.
3. Given câu đã lưu, When người làm chọn đúng toàn bộ đáp án đúng và không chọn đáp án sai, Then được đủ điểm; mọi trường hợp khác được 0.
4. Given người soạn đang soạn, When xem câu, Then thấy ghi chú về cách chấm "đúng toàn bộ mới có điểm". *(giả định: hiển thị cách chấm để người soạn đặt điểm hợp lý)*

**Truy vết**: FR-S09(b), FR-S10, US2 (Acceptance 2)

#### S-US2.4 — Câu tự luận
**As a** người soạn đề **I want** thêm câu tự luận có giới hạn số từ và hướng dẫn chấm **so that** người chấm chấm thống nhất.

**Acceptance (Given/When/Then)**:
1. Given bài nháp, When thêm câu tự luận với nội dung, kỹ năng, điểm, giới hạn số từ (tùy chọn) và hướng dẫn chấm (tùy chọn), Then câu được lưu.
2. Given câu có hướng dẫn chấm, When người làm mở bài hoặc xem kết quả, Then không thấy hướng dẫn chấm; chỉ người chấm thấy.
3. Given câu có giới hạn số từ, When người làm nhập câu trả lời, Then thấy số từ hiện tại và giới hạn. *(giả định: vượt giới hạn có bị chặn nộp hay chỉ cảnh báo chưa được spec nói, mặc định chỉ cảnh báo)*
4. Given câu tự luận, When người làm nộp, Then câu ở trạng thái chờ chấm tay (không chấm tự động, kể cả bằng AI).

**Truy vết**: FR-S09(c), FR-S10, FR-S27, Assumptions (không chấm AI)

#### S-US2.5 — Nhóm câu nghe và tải tệp âm thanh
**As a** người soạn đề **I want** tạo nhóm câu nghe gồm một tệp âm thanh và nhiều câu con **so that** kiểm tra được kỹ năng Nghe.

**Acceptance (Given/When/Then)**:
1. Given bài nháp, When tạo nhóm nghe và tải lên tệp mp3, m4a, wav hoặc webm không quá 20 MB, Then tệp được lưu qua dịch vụ lưu trữ tệp và người soạn nghe thử được ngay trong trình soạn.
2. Given tệp sai định dạng hoặc lớn hơn 20 MB, When tải lên, Then hệ thống từ chối và nêu lý do.
3. Given nhóm nghe, When thêm câu con loại trắc nghiệm một đáp án, nhiều đáp án hoặc tự luận, Then các câu con hiển thị dưới đoạn nghe.
4. Given nhóm nghe, When đặt số lần nghe tối đa (tùy chọn), Then giá trị được lưu và áp dụng khi làm bài (S-US3.4).
5. Given đổi nhà cung cấp lưu trữ tệp, When cấu hình triển khai thay đổi, Then không phải sửa nghiệp vụ (constitution II).

**Truy vết**: FR-S09(d), FR-S13, US2 (Acceptance 3), FR-029 (001)

#### S-US2.6 — Nhóm câu đọc
**As a** người soạn đề **I want** tạo một đoạn văn chung kèm nhiều câu con **so that** soạn được bài đọc hiểu.

**Acceptance (Given/When/Then)**:
1. Given bài nháp, When tạo nhóm đọc với đoạn văn và thêm các câu con, Then câu con hiển thị dưới đoạn văn cả trong trình soạn lẫn khi làm bài.
2. Given nhóm đọc chưa có đoạn văn hoặc chưa có câu con, When kiểm lỗi, Then hệ thống báo lỗi. *(xem M-9: FR-S12 chưa liệt kê lỗi này)*

**Truy vết**: FR-S09 (nhóm câu đọc), Key Entities "Nhóm câu"

#### S-US2.7 — Thao tác soạn nhanh
**As a** người soạn đề **I want** thêm câu bằng một thao tác, sửa tại chỗ, kéo thả, nhân bản, xóa có hoàn tác, tự lưu và xem tổng điểm theo kỹ năng **so that** soạn một bài 20 câu trong dưới 30 phút.

**Acceptance (Given/When/Then)**:
1. Given trình soạn, When chọn một loại câu, Then câu mới loại đó xuất hiện bằng một thao tác và sửa được trực tiếp tại chỗ.
2. Given nhiều câu hoặc nhiều lựa chọn, When kéo thả, Then thứ tự mới được lưu.
3. Given một câu, When bấm nhân bản, Then có bản sao ngay bên dưới, sửa độc lập.
4. Given vừa xóa một câu, When bấm hoàn tác trong cùng phiên soạn, Then câu được khôi phục đúng vị trí.
5. Given người soạn đang sửa, When ngừng thao tác hoặc rời trang, Then nháp đã được tự động lưu, mở lại thấy thay đổi mới nhất.
6. Given bài đang soạn, When xem bảng tổng điểm, Then thấy tổng điểm theo từng kỹ năng, cập nhật ngay khi thêm/sửa/xóa câu.
7. Given một câu trắc nghiệm, When bật "xáo trộn lựa chọn", Then thứ tự lựa chọn được xáo khi làm bài nhưng chấm vẫn đúng.

**Truy vết**: FR-S11, US2 (mô tả), SC-S03

#### S-US2.8 — Xem trước như người làm bài
**As a** người soạn đề **I want** xem trước và làm thử bài **so that** tôi thấy đúng như người làm bài trước khi xuất bản.

**Acceptance (Given/When/Then)**:
1. Given bài nháp hoặc đã xuất bản, When bấm Xem trước, Then người soạn thấy giao diện như người làm bài và làm thử được (chọn đáp án, nghe âm thanh, nhập tự luận).
2. Given đang xem trước, When nộp hoặc thoát, Then không có lượt làm nào được ghi nhận, không ảnh hưởng thống kê hay giới hạn làm lại.

**Truy vết**: FR-S11, US2 (Acceptance 7)

#### S-US2.9 — Kiểm lỗi và xuất bản
**As a** người soạn đề **I want** hệ thống chặn xuất bản bài có lỗi và chỉ rõ chỗ sửa **so that** không có đề lỗi đến tay người làm.

**Acceptance (Given/When/Then)**:
1. Given bài nháp không có lỗi, When bấm Xuất bản, Then bài chuyển "Đã xuất bản" và hiện trong thư viện với trạng thái đó.
2. Given bài có lỗi, When bấm Xuất bản, Then hệ thống chặn và liệt kê từng lỗi kèm vị trí, gồm: bài không có câu; câu trắc nghiệm thiếu đáp án đúng, có lựa chọn trống hoặc trùng; nhóm nghe thiếu âm thanh hoặc không có câu con; câu thiếu kỹ năng hoặc điểm; bài mục đích Test đầu vào (hoặc Cả hai) thiếu thời gian làm bài.
3. Given danh sách lỗi, When bấm vào một lỗi, Then trình soạn đưa tới đúng câu/nhóm cần sửa. *(giả định về cách "kèm chỗ cần sửa")*

**Truy vết**: FR-S12, US2 (Acceptance 4), US2 Independent Test

#### S-US2.10 — Nhân bản cả bài
**As a** người soạn đề **I want** nhân bản một bài **so that** tạo biến thể mà không làm lại từ đầu.

**Acceptance (Given/When/Then)**:
1. Given một bài bất kỳ (nháp, đã xuất bản hoặc gỡ xuất bản), When bấm Nhân bản, Then có một bài nháp mới với đủ câu hỏi, đáp án, nhóm câu, âm thanh và bảng ngưỡng CEFR.
2. Given bản nhân bản, When sửa, Then bài gốc không đổi, và ngược lại.
3. Given giáo viên nhân bản một bài trong thư viện chung, When lưu, Then bản nháp mới thuộc bài riêng của giáo viên đó. *(giả định, xem M-15)*

**Truy vết**: FR-S07, US2 (Acceptance 5)

#### S-US2.11 — Phiên bản mới khi sửa bài đã có lượt làm
**As a** giáo vụ **I want** sửa bài đã có người làm mà không làm sai kết quả cũ **so that** đề được cải thiện mà lịch sử vẫn đúng.

**Acceptance (Given/When/Then)**:
1. Given bài đã xuất bản và đã có lượt làm, When người soạn bấm sửa, Then hệ thống tạo phiên bản nháp mới; phiên bản đang xuất bản không đổi.
2. Given các lượt làm cũ, When xem lại hoặc chấm, Then đề, câu trả lời, điểm và việc chấm gắn với đúng phiên bản đã làm.
3. Given phiên bản nháp mới được xuất bản, When có người bắt đầu lượt mới, Then họ làm phiên bản mới. *(xem M-7: bài test đầu vào công khai có tự chuyển sang phiên bản mới không)*

**Truy vết**: FR-S14, FR-S08, US2 (Acceptance 6), Key Entities "Phiên bản bài kiểm tra"

#### S-US2.12 — Gỡ xuất bản, không xóa bài đã có lượt làm
**As a** giáo vụ **I want** gỡ xuất bản một bài **so that** bài không được giao mới nữa nhưng dữ liệu cũ vẫn còn.

**Acceptance (Given/When/Then)**:
1. Given bài đã xuất bản, When gỡ xuất bản, Then bài chuyển "Gỡ xuất bản" và không giao mới được nữa.
2. Given bài đang được giao cho học viên, When gỡ xuất bản, Then các lần giao đã có vẫn làm được tới hạn.
3. Given bài đã có lượt làm, When cố xóa, Then hệ thống không cho xóa vĩnh viễn.
4. Given bài đang là test đầu vào công khai, When gỡ xuất bản, Then *(xem M-8: spec chưa nói; đề xuất chặn hoặc yêu cầu chọn bài khác trước)*.

**Truy vết**: FR-S07, FR-S08, Edge Case "Giáo vụ gỡ xuất bản bài đang được giao"

#### S-US2.13 — Bảng ngưỡng CEFR của bài test đầu vào
**As a** giáo vụ **I want** xem và sửa bảng ngưỡng phần trăm quy đổi CEFR của từng bài test đầu vào **so that** trung tâm hiệu chỉnh khi có dữ liệu thực tế.

**Acceptance (Given/When/Then)**:
1. Given bài mới có mục đích Test đầu vào, When tạo, Then bảng ngưỡng mặc định là: dưới 20% A1, 20–39% A2, 40–59% B1, 60–74% B2, 75–89% C1, từ 90% C2.
2. Given người soạn sửa ngưỡng, When lưu bảng có khoảng chồng lấn hoặc bỏ sót, Then hệ thống từ chối và chỉ rõ chỗ sai. *(giả định: spec chưa nêu quy tắc hợp lệ của bảng)*
3. Given bảng ngưỡng hợp lệ, When có lượt làm được chấm, Then mức CEFR của mỗi kỹ năng quy theo bảng của phiên bản đã làm.

**Truy vết**: FR-S17, Key Entities "Bài kiểm tra" (bảng ngưỡng CEFR), Assumptions (ngưỡng mặc định)

#### S-US2.14 — Đặt bài test đầu vào công khai
**As a** giáo vụ **I want** chọn một bài đã xuất bản làm test đầu vào công khai **so that** người tự đăng ký có bài để làm.

**Acceptance (Given/When/Then)**:
1. Given bài đã xuất bản với mục đích Test đầu vào (hoặc Cả hai), When giáo vụ đặt làm test đầu vào công khai, Then bài đó thay bài cũ; tại mọi thời điểm có tối đa một bài công khai.
2. Given bài ở trạng thái Nháp, Gỡ xuất bản hoặc mục đích chỉ Dạy học, When cố đặt làm test công khai, Then hệ thống từ chối.
3. Given người dùng đang làm dở bài cũ, When giáo vụ đổi sang bài khác, Then lượt dở vẫn hoàn thành theo bài và phiên bản cũ.
4. Given người dùng là giáo viên, When cố đặt bài công khai, Then hệ thống từ chối.

**Truy vết**: FR-S07, FR-S15, Edge Case "Giáo vụ đổi bài test đầu vào công khai", Key Entities "Cài đặt test đầu vào công khai"

---

### US3 — Học viên tiềm năng làm test thử và xem trình độ sơ bộ (P1)

#### S-US3.1 — Mở mục test thử và bắt đầu lượt làm
**As a** học viên tiềm năng **I want** mở "Test thử trình độ" và bấm Bắt đầu **so that** tôi đánh giá trình độ của mình.

**Acceptance (Given/When/Then)**:
1. Given có bài đang là test đầu vào công khai, When bấm "Bắt đầu", Then một lượt làm bắt đầu gắn với phiên bản hiện hành, đồng hồ chạy theo thời gian của bài.
2. Given chưa có bài công khai nào, When mở mục test, Then thấy thông báo tạm chưa có bài test, kèm nút yêu cầu tư vấn.
3. Given trước khi bắt đầu, When xem màn giới thiệu, Then thấy tên, hướng dẫn, thời gian làm bài và ghi chú đây là kết quả sơ bộ. *(giả định về nội dung màn giới thiệu)*
4. Given tài khoản "Chờ đồng ý người giám hộ" hoặc chưa xác thực, When cố bắt đầu, Then hệ thống từ chối.

**Truy vết**: FR-S15, FR-S05, US3 (Acceptance 1, 7)

#### S-US3.2 — Lưu câu trả lời liên tục, đồng hồ phía hệ thống
**As a** người làm bài **I want** câu trả lời không mất khi tải lại hoặc mất mạng **so that** tôi không phải làm lại.

**Acceptance (Given/When/Then)**:
1. Given lượt làm đang mở, When người làm chọn/nhập câu trả lời, Then câu trả lời được lưu liên tục lên hệ thống.
2. Given lượt dở, When tải lại trang hoặc mất mạng rồi vào lại trong thời gian làm bài, Then các câu đã trả lời vẫn còn và đồng hồ tiếp tục, không đặt lại.
3. Given người làm chỉnh đồng hồ máy, When làm bài, Then thời gian còn lại vẫn tính theo hệ thống.
4. Given người làm mở bài ở hai thẻ trình duyệt, When trả lời ở cả hai, Then chỉ có một lượt làm và câu trả lời lưu sau cùng được giữ.
5. Given đã có một lượt đang mở với cùng bài/lần giao, When cố bắt đầu lượt mới, Then hệ thống mở lại lượt đang mở.

**Truy vết**: FR-S16, US3 (Acceptance 2), Edge Case "hai thẻ trình duyệt", SC-S06

#### S-US3.3 — Tự nộp khi hết giờ
**As a** người làm bài **I want** bài tự nộp khi hết giờ **so that** các câu đã làm vẫn được tính.

**Acceptance (Given/When/Then)**:
1. Given lượt làm có giới hạn thời gian, When hết giờ mà người làm chưa bấm nộp, Then hệ thống tự nộp các câu đã trả lời, kể cả khi người làm đã đóng trình duyệt.
2. Given hết giờ, When người làm cố gửi thêm câu trả lời, Then hệ thống không nhận.
3. Given lượt được tự nộp, When người làm vào lại, Then thấy kết quả như khi tự nộp.

**Truy vết**: FR-S16, US3 (Acceptance 3)

#### S-US3.4 — Nghe đoạn âm thanh và báo lỗi âm thanh
**As a** người làm bài **I want** nghe đoạn âm thanh trong giới hạn số lần, và báo lỗi khi không phát được **so that** phần nghe công bằng và người chấm biết sự cố.

**Acceptance (Given/When/Then)**:
1. Given nhóm nghe không giới hạn số lần, When người làm bấm nghe, Then nghe lại được nhiều lần.
2. Given nhóm nghe có số lần nghe tối đa, When đã nghe đủ số lần, Then không phát thêm được. *(xem M-13: tải lại trang có đặt lại số lần nghe không)*
3. Given âm thanh không phát được trên thiết bị, When người làm bấm "Báo lỗi âm thanh", Then lỗi được gắn vào lượt làm, người làm vẫn trả lời và nộp được, và người chấm thấy cờ lỗi.

**Truy vết**: FR-S09(d), Edge Case "Tệp âm thanh không phát được"

#### S-US3.5 — Chấm tự động và kết quả CEFR theo kỹ năng
**As a** học viên tiềm năng **I want** thấy ngay điểm và mức CEFR sơ bộ của từng kỹ năng khi nộp **so that** tôi biết trình độ để quyết định đăng ký.

**Acceptance (Given/When/Then)**:
1. Given bài đã nộp, When người làm xem kết quả, Then câu trắc nghiệm đã được chấm ngay theo FR-S10, và mỗi kỹ năng có câu tự chấm hiện điểm đạt / điểm tối đa và mức CEFR theo bảng ngưỡng của phiên bản đã làm.
2. Given kỹ năng còn câu tự luận chưa chấm, When xem kết quả, Then kỹ năng đó hiện "Đang chờ chấm".
3. Given kỹ năng không có câu nào trong bài (ví dụ Nói), When xem kết quả, Then hiện "Chưa đánh giá", không suy ra mức.
4. Given trang kết quả, When hiển thị, Then có ghi chú đây là kết quả sơ bộ, chưa phải kiểm tra đầu vào chính thức.
5. Given trang kết quả bài test đầu vào, When người làm xem câu trả lời của mình, Then không thấy đáp án đúng, giải thích đáp án hay hướng dẫn chấm.
6. Given đối chiếu tay với đáp án, When so với điểm tự chấm, Then đúng 100%.

**Truy vết**: FR-S10, FR-S17, FR-S20, US3 (Acceptance 4), Edge Case "Kỹ năng không có câu", SC-S04, SC-S05

#### S-US3.6 — Chấm câu tự luận của bài test đầu vào
**As a** giáo vụ (hoặc giáo viên được giao chấm) **I want** chấm từng câu tự luận với điểm và nhận xét **so that** kết quả của người làm được hoàn tất.

**Acceptance (Given/When/Then)**:
1. Given có lượt làm chờ chấm, When giáo vụ mở danh sách chờ chấm, Then thấy các lượt có câu tự luận chưa chấm, kèm cờ lỗi âm thanh nếu có. *(giả định: có danh sách chờ chấm)*
2. Given đang chấm một câu, When nhập điểm từ 0 tới điểm tối đa của câu và nhận xét (tùy chọn), Then lưu được; điểm ngoài khoảng bị từ chối.
3. Given người chấm, When xem câu, Then thấy hướng dẫn chấm của câu.
4. Given mọi câu tự luận của một kỹ năng đã chấm, When lưu, Then kỹ năng đó được cập nhật điểm và mức CEFR.
5. Given mọi câu tự luận của lượt đã chấm, When lưu câu cuối, Then lượt chuyển "Hoàn tất" và người làm nhận thông báo. *(xem M-18: kênh thông báo)*
6. Given giáo viên không được giao chấm lượt đó, When cố chấm hoặc xem, Then hệ thống từ chối.

**Truy vết**: FR-S18, FR-S17, FR-S27, US3 (Acceptance 5)

#### S-US3.7 — Giáo vụ giao giáo viên chấm bài test đầu vào
**As a** giáo vụ **I want** giao một lượt test đầu vào cho giáo viên chấm **so that** chia tải chấm tự luận.

**Acceptance (Given/When/Then)**:
1. Given lượt làm có câu tự luận chưa chấm, When giáo vụ chọn một giáo viên để giao chấm, Then giáo viên đó thấy lượt trong danh sách cần chấm. *(xem M-11: spec chưa mô tả luồng giao chấm)*
2. Given giáo viên được giao, When mở lượt, Then chỉ thấy bài làm của lượt đó, không thấy dữ liệu khác của người làm ngoài phạm vi cần cho việc chấm. *(giả định)*

**Truy vết**: FR-S18, FR-S27

#### S-US3.8 — Thời hạn làm lại và cho làm lại sớm
**As a** người làm bài **I want** biết khi nào được làm lại, và **as a** giáo vụ **I want** cho một tài khoản làm lại sớm **so that** kết quả không bị làm lại tùy tiện nhưng vẫn linh hoạt khi cần.

**Acceptance (Given/When/Then)**:
1. Given người làm đã nộp một lượt chưa quá 30 ngày (mặc định, đổi qua cấu hình triển khai), When muốn làm lại, Then hệ thống báo ngày được làm lại và vẫn cho xem kết quả gần nhất.
2. Given lượt trước đã nộp và đã qua thời hạn, When bấm Bắt đầu, Then lượt mới bắt đầu. *(xem M-10: mốc tính 30 ngày)*
3. Given giáo vụ mở hồ sơ một tài khoản, When bấm cho phép làm lại sớm, Then tài khoản đó bắt đầu được một lượt mới ngay. *(giả định: quyền làm lại sớm dùng cho một lượt)*

**Truy vết**: FR-S15, US3 (Acceptance 6), Assumptions (30 ngày, cấu hình triển khai)

#### S-US3.9 — Ghi kết quả test thử vào hồ sơ năng lực
**As a** giáo viên phụ trách **I want** thấy kết quả test thử của học viên mới trong hồ sơ năng lực **so that** tôi biết điểm xuất phát khi chuẩn bị kiểm tra đầu vào chính thức.

**Acceptance (Given/When/Then)**:
1. Given lượt test thử đã nộp, When kết quả được tính, Then hồ sơ năng lực của học viên có mục "trình độ sơ bộ (test thử)" kèm nguồn và ngày làm. *(giả định: ghi khi có kết quả, cập nhật khi chấm xong tự luận)*
2. Given học viên đã có kiểm tra đầu vào chính thức do giáo viên ghi (FR-016 của 001), When xem hồ sơ năng lực, Then kiểm tra chính thức là nguồn chính; test thử không ghi đè.
3. Given giáo viên được phân công cho học viên, When mở hồ sơ, Then xem được kết quả test thử và bài làm của học viên đó.
4. Given giáo viên không phụ trách học viên, When cố xem, Then hệ thống từ chối.

**Truy vết**: FR-S19, FR-S27, FR-016 (001). Ghi chú thực thi: reverse-engineering §9.7 (bảng hồ sơ năng lực hiện bắt buộc đủ 5 kỹ năng, bản mới nhất là bản hiện tại).

#### S-US3.10 — Học viên đang học làm test thử
**As a** học viên đang học **I want** làm bài test đầu vào công khai **so that** tôi tự kiểm tra trình độ giữa khóa.

**Acceptance (Given/When/Then)**:
1. Given học viên đang học, When mở mục test thử, Then làm được theo cùng luồng và cùng thời hạn làm lại như học viên tiềm năng.
2. Given học viên đang học nộp bài, When xem kết quả, Then thấy kết quả sơ bộ và kết quả được ghi vào hồ sơ năng lực như S-US3.9, không thay kiểm tra chính thức.

**Truy vết**: FR-S15, FR-S19

---

### US4 — Sau test: yêu cầu tư vấn hoặc đăng ký học luôn (P2)

#### S-US4.1 — Gửi yêu cầu tư vấn
**As a** học viên tiềm năng **I want** để lại số điện thoại, khung giờ tiện liên hệ và ghi chú **so that** trung tâm gọi tư vấn cho tôi.

**Acceptance (Given/When/Then)**:
1. Given học viên tiềm năng ở trang kết quả hoặc trang chào, When gửi yêu cầu tư vấn, Then yêu cầu được tạo ở trạng thái "Mới".
2. Given hồ sơ chưa có số điện thoại, When gửi không có số điện thoại, Then hệ thống từ chối và yêu cầu nhập. Given hồ sơ đã có số điện thoại, Then số đó được điền sẵn và không bắt buộc nhập lại.
3. Given người dùng đã có một yêu cầu đang mở, When gửi thêm, Then hệ thống chặn và cho xem yêu cầu đang mở. *(xem M-12: "Đã liên hệ" có tính là đang mở không)*
4. Given yêu cầu được gửi, When xử lý xong, Then giáo vụ nhận thông báo trong hệ thống và email trong vòng 1 phút, và yêu cầu nằm trong danh sách kèm kết quả test gần nhất nếu có.
5. Given người dùng chưa làm test, When gửi yêu cầu, Then vẫn gửi được.

**Truy vết**: FR-S21, US4 (Acceptance 1), US4 Independent Test, SC-S08

#### S-US4.2 — Giáo vụ xử lý yêu cầu tư vấn
**As a** giáo vụ **I want** xem, lọc và cập nhật trạng thái yêu cầu tư vấn **so that** không bỏ sót người cần liên hệ.

**Acceptance (Given/When/Then)**:
1. Given có yêu cầu tư vấn, When giáo vụ mở danh sách "Yêu cầu tư vấn", Then lọc được theo Mới / Đã liên hệ / Đã đóng.
2. Given một yêu cầu, When đánh dấu "Đã liên hệ" hoặc "Đã đóng" kèm ghi chú, Then trạng thái được lưu cùng người xử lý và thời điểm.
3. Given một yêu cầu, When giáo vụ mở chi tiết, Then thấy thông tin người gửi và kết quả test gần nhất.
4. Given người dùng là giáo viên hoặc học viên khác, When cố xem danh sách, Then hệ thống từ chối.

**Truy vết**: FR-S21, US4 (Acceptance 2)

#### S-US4.3 — Giáo vụ đánh dấu gói mở bán cho tự đăng ký
**As a** giáo vụ **I want** chọn gói nào mở bán cho tự đăng ký **so that** người ngoài chỉ thấy gói trung tâm muốn bán.

**Acceptance (Given/When/Then)**:
1. Given một gói học, When giáo vụ bật "mở bán cho tự đăng ký", Then gói hiện cho học viên tiềm năng kèm khóa học, số buổi, thời lượng, thời hạn và giá.
2. Given gói không bật cờ hoặc gói ngừng hoạt động, When học viên tiềm năng xem danh sách, Then gói không xuất hiện và không đăng ký được (kể cả gọi thẳng API).
3. Given gói mới tạo, When chưa chỉnh cờ, Then mặc định không mở bán. *(giả định)*

**Truy vết**: FR-S24

#### S-US4.4 — Học viên tiềm năng tự đăng ký gói học
**As a** học viên tiềm năng **I want** chọn một gói đang mở bán và xác nhận **so that** tôi bắt đầu thủ tục học ngay.

**Acceptance (Given/When/Then)**:
1. Given gói đang mở bán, When xác nhận đăng ký, Then ghi danh được tạo ở trạng thái "Chờ thanh toán", học phí bằng giá gói lúc đăng ký, chưa có giáo viên phụ trách, nguồn "Tự đăng ký".
2. Given ghi danh vừa tạo, When hoàn tất, Then người dùng thấy hướng dẫn thanh toán thủ công (S-US4.5) và giáo vụ được thông báo trong vòng 1 phút.
3. Given học viên đã có một ghi danh tự đăng ký đang "Chờ thanh toán", When đăng ký thêm gói, Then hệ thống chặn và gợi ý liên hệ giáo vụ.
4. Given giá gói thay đổi sau khi đăng ký, When xem ghi danh, Then học phí vẫn là giá lúc đăng ký.
5. Given chưa thanh toán và chưa có giáo viên, When học viên cố đặt lịch, Then hệ thống từ chối.

**Truy vết**: FR-S22, FR-S24, FR-S05, US4 (Acceptance 3, 5), SC-S08, Assumptions (không thanh toán trực tuyến)

#### S-US4.5 — Hướng dẫn thanh toán thủ công do giáo vụ cấu hình
**As a** giáo vụ **I want** soạn nội dung hướng dẫn thanh toán thủ công **so that** người tự đăng ký biết chuyển khoản thế nào.

**Acceptance (Given/When/Then)**:
1. Given giáo vụ, When cập nhật nội dung hướng dẫn thanh toán, Then nội dung mới hiện cho người đăng ký sau đó và ở trang ghi danh "Chờ thanh toán". *(xem M-16: spec không nói có màn hình cấu hình hay qua cấu hình triển khai)*
2. Given học viên có ghi danh "Chờ thanh toán", When mở ghi danh, Then xem lại được hướng dẫn thanh toán.

**Truy vết**: FR-S22

#### S-US4.6 — Giáo vụ phân công giáo viên và kích hoạt ghi danh tự đăng ký
**As a** giáo vụ **I want** phân công giáo viên cho ghi danh tự đăng ký và ghi nhận thanh toán **so that** học viên bắt đầu học theo quy trình hiện có.

**Acceptance (Given/When/Then)**:
1. Given ghi danh tự đăng ký "Chờ thanh toán" chưa có giáo viên, When giáo vụ phân công giáo viên, Then ghi danh có giáo viên phụ trách và giáo viên thấy học viên trong danh sách của mình.
2. Given ghi danh đã có giáo viên, When giáo vụ ghi nhận thanh toán đầu tiên, Then ghi danh chuyển "Đang dùng" theo quy tắc FR-024/025 của 001 và học viên đặt lịch được với giáo viên phụ trách.
3. Given ghi danh chưa có giáo viên, When có thanh toán đầu tiên, Then ghi danh không chuyển "Đang dùng". *(xem M-4: thứ tự thanh toán trước phân công sau)*
4. Given ghi danh đã "Đang dùng", When xem công nợ và hạn sử dụng, Then tính như FR-024/025 của 001.

**Truy vết**: FR-S23, US4 (Acceptance 4), US4 Independent Test

#### S-US4.7 — Học viên tự hủy ghi danh chưa thanh toán
**As a** học viên tiềm năng **I want** tự hủy ghi danh khi chưa thanh toán **so that** tôi đổi ý mà không phải gọi trung tâm.

**Acceptance (Given/When/Then)**:
1. Given ghi danh tự đăng ký chưa có thanh toán nào, When học viên hủy, Then ghi danh chuyển "Đã hủy" và giáo vụ được thông báo.
2. Given ghi danh đã có thanh toán, When học viên cố hủy, Then hệ thống từ chối và gợi ý liên hệ giáo vụ.
3. Given ghi danh do giáo vụ tạo, When học viên cố hủy, Then hệ thống từ chối. *(giả định: FR-S23 chỉ cho tự hủy ghi danh tự đăng ký)*
4. Given đã hủy, When học viên muốn đăng ký lại, Then đăng ký được một gói mới (không còn ghi danh "Chờ thanh toán" treo).

**Truy vết**: FR-S23, US4 (Acceptance 6)

---

### US5 — Giáo viên giao bài kiểm tra cho học viên trong dạy học (P3)

#### S-US5.1 — Giáo viên soạn bài riêng
**As a** giáo viên **I want** tự soạn bài riêng bằng cùng công cụ soạn **so that** kiểm tra đúng nội dung tôi dạy.

**Acceptance (Given/When/Then)**:
1. Given giáo viên, When tạo bài, Then bài thuộc phạm vi riêng của giáo viên đó, dùng đủ loại câu và thao tác như S-US2.2..S-US2.10.
2. Given bài riêng của giáo viên A, When giáo viên B tìm trong thư viện, Then không thấy. *(giả định, xem M-15)*
3. Given giáo viên, When xem thư viện chung, Then thấy và dùng được mọi bài đã xuất bản, nhưng không sửa được bài của thư viện chung.

**Truy vết**: FR-S07, US5 (mô tả)

#### S-US5.2 — Giao bài kiểm tra cho học viên
**As a** giáo viên **I want** giao một bài đã xuất bản cho học viên mình phụ trách, có hạn làm tùy chọn **so that** học viên làm bài ngoài giờ học.

**Acceptance (Given/When/Then)**:
1. Given giáo viên phụ trách học viên A, When giao bài đã xuất bản (mục đích Dạy học hoặc Cả hai) cho A, có hoặc không có hạn, Then A nhận thông báo và thấy bài trong "Bài kiểm tra được giao".
2. Given giáo viên không phụ trách học viên B, When cố giao bài cho B, Then hệ thống từ chối.
3. Given bài mục đích chỉ Test đầu vào, bài nháp hoặc gỡ xuất bản, When cố giao, Then hệ thống từ chối.
4. Given lúc giao, When người giao chọn có cho học viên xem đáp án sau khi chấm hay không, Then lựa chọn được lưu với lần giao. *(xem M-2)*
5. Given giáo vụ, When giao bài cho bất kỳ học viên nào, Then được phép. *(xem M-3)*

**Truy vết**: FR-S25, US5 (Acceptance 1, 2)

#### S-US5.3 — Học viên làm bài được giao, nộp trễ
**As a** học viên đang học **I want** làm bài được giao giống luồng test thử **so that** không phải học cách dùng mới.

**Acceptance (Given/When/Then)**:
1. Given có bài được giao, When học viên làm, Then lưu liên tục, đồng hồ (nếu bài có thời gian) và tự nộp hoạt động như S-US3.2, S-US3.3.
2. Given đã quá hạn làm, When học viên nộp, Then bài vẫn được nhận và đánh dấu trễ.
3. Given mỗi lần giao, When học viên mở lại, Then chỉ có một lượt đang mở cho lần giao đó.

**Truy vết**: FR-S25, FR-S16, US5 (Acceptance 3)

#### S-US5.4 — Chấm tự luận và quy điểm 0–10
**As a** giáo viên phụ trách **I want** chấm từng câu tự luận với điểm và nhận xét **so that** học viên nhận điểm 0–10 đầy đủ.

**Acceptance (Given/When/Then)**:
1. Given học viên nộp bài có câu tự luận, When giáo viên phụ trách chấm từng câu (điểm từ 0 tới điểm tối đa, nhận xét), Then điểm được lưu.
2. Given mọi câu đã có điểm, When tính kết quả, Then có điểm từng câu, điểm theo kỹ năng và tổng điểm quy về thang 0–10 làm tròn 0,1.
3. Given bài chỉ có trắc nghiệm, When nộp, Then điểm 0–10 có ngay.
4. Given giáo viên không phụ trách, When cố chấm hoặc xem kết quả, Then hệ thống từ chối.

**Truy vết**: FR-S26, FR-S10, US5 (Acceptance 2, 4)

#### S-US5.5 — Xem kết quả và trang tiến bộ
**As a** học viên đang học **I want** xem điểm, nhận xét và (nếu được phép) đáp án đúng, và thấy điểm trong trang tiến bộ **so that** tôi biết mình tiến bộ thế nào.

**Acceptance (Given/When/Then)**:
1. Given bài đã chấm xong, When học viên xem kết quả, Then thấy điểm 0–10, điểm theo kỹ năng, nhận xét từng câu tự luận.
2. Given người giao cho phép xem đáp án, When bài đã chấm xong, Then học viên thấy đáp án đúng (và giải thích nếu có). Given không cho phép, Then không thấy.
3. Given lượt làm còn mở, When học viên truy vấn, Then không nhận được đáp án đúng hay hướng dẫn chấm.
4. Given kết quả hoàn tất, When học viên hoặc giáo viên phụ trách mở trang tiến bộ, Then thấy điểm bài kiểm tra; dữ liệu được lưu có cấu trúc (FR-028 của 001).
5. Given bài tập văn bản của 001 (FR-020), When có chức năng bài kiểm tra được giao, Then bài tập cũ vẫn hoạt động như cũ.

**Truy vết**: FR-S26, FR-S27, US5 (Acceptance 4), FR-021, FR-028 và FR-020 (001), Assumptions

---

### Xuyên suốt

#### S-X.1 — Phân quyền và che đáp án
**As a** trung tâm **I want** mọi thao tác được kiểm quyền ở hệ thống và đáp án không lộ **so that** dữ liệu và giá trị của đề được bảo vệ.

**Acceptance (Given/When/Then)**:
1. Given học viên (tiềm năng hoặc đang học), When truy vấn lượt làm, kết quả, yêu cầu tư vấn, ghi danh của người khác bằng API, Then bị từ chối.
2. Given giáo viên, When truy vấn bài làm của học viên không phụ trách và không thuộc bài test đầu vào được giao chấm, Then bị từ chối.
3. Given lượt làm còn mở, When kiểm tra mọi phản hồi gửi tới người làm, Then không chứa đáp án đúng, giải thích đáp án hay hướng dẫn chấm.
4. Given bài test đầu vào đã nộp, When người làm xem kết quả, Then không chứa đáp án đúng.
5. Given các quy tắc trên, When chạy test tự động, Then có test phân quyền bắt buộc trước khi merge (constitution IV).

**Truy vết**: FR-S27, FR-S20, SC-S05, constitution IV và V

#### S-X.2 — Ẩn danh hóa dữ liệu mới
**As a** giáo vụ **I want** ẩn danh hóa của 001 bao gồm dữ liệu mới của feature này **so that** yêu cầu xóa dữ liệu được thực hiện đầy đủ.

**Acceptance (Given/When/Then)**:
1. Given yêu cầu xóa hợp lệ của một học viên (tiềm năng hoặc đang học), When giáo vụ ẩn danh hóa, Then câu trả lời tự luận, nhận xét chấm, cờ báo lỗi âm thanh, yêu cầu tư vấn (số điện thoại, ghi chú, ghi chú xử lý) và thông tin đăng ký bị xóa nội dung định danh.
2. Given đã ẩn danh hóa, When xem thống kê, Then điểm số vẫn còn ở dạng không định danh.
3. Given tài khoản đã ẩn danh hóa, When có thao tác ghi dữ liệu mới cho tài khoản đó (lượt làm, yêu cầu, ghi danh), Then hệ thống từ chối.
4. Given token xác thực email còn hiệu lực, When ẩn danh hóa, Then token bị thu hồi.

**Truy vết**: FR-S28, Edge Case "Học viên tiềm năng yêu cầu xóa dữ liệu", FR-031 (001)

---

## Gaps

### FR không có story
- **Không có.** Cả 28 FR (FR-S01..FR-S28) đều có ít nhất một story. Bảng truy vết ngược:

| FR | Story |
|----|-------|
| FR-S01 | S-US1.1 |
| FR-S02 | S-US1.2, S-US1.3 |
| FR-S03 | S-US1.3, S-US1.4, S-US1.5 |
| FR-S04 | S-US1.2, S-US1.6, S-US1.7 |
| FR-S05 | S-US1.2, S-US1.8, S-US3.1, S-US4.4 |
| FR-S06 | S-US1.7, S-US1.9 |
| FR-S07 | S-US2.1, S-US2.10, S-US2.12, S-US2.14, S-US5.1 |
| FR-S08 | S-US2.1, S-US2.11, S-US2.12 |
| FR-S09 | S-US2.2..S-US2.6, S-US3.4 |
| FR-S10 | S-US2.2, S-US2.3, S-US2.4, S-US3.5, S-US5.4 |
| FR-S11 | S-US2.7, S-US2.8 |
| FR-S12 | S-US2.9 |
| FR-S13 | S-US2.5 |
| FR-S14 | S-US2.11 |
| FR-S15 | S-US2.14, S-US3.1, S-US3.8, S-US3.10 |
| FR-S16 | S-US3.2, S-US3.3, S-US5.3 |
| FR-S17 | S-US2.13, S-US3.5, S-US3.6 |
| FR-S18 | S-US3.6, S-US3.7 |
| FR-S19 | S-US3.9, S-US3.10 |
| FR-S20 | S-US3.5, S-X.1 |
| FR-S21 | S-US4.1, S-US4.2 |
| FR-S22 | S-US4.4, S-US4.5 |
| FR-S23 | S-US4.6, S-US4.7 |
| FR-S24 | S-US4.3, S-US4.4 |
| FR-S25 | S-US5.2, S-US5.3 |
| FR-S26 | S-US5.4, S-US5.5 |
| FR-S27 | S-US1.8, S-US3.6, S-US3.7, S-US3.9, S-X.1 |
| FR-S28 | S-X.2 |

### Success Criteria không có story riêng
- **SC-S01, SC-S02** (thời gian đăng ký, email đến trong 2 phút): yêu cầu phi chức năng, chuyển sang bước NFR. S-US1.1/S-US1.2 chỉ kiểm chức năng.
- **SC-S03** (soạn bài 20 câu dưới 30 phút): mục tiêu của S-US2.7, cần kiểm bằng thử nghiệm với người dùng, không kiểm tự động được.
- **SC-S07** (30% chuyển đổi sau 3 tháng): chỉ số kinh doanh đo sau ra mắt; spec không yêu cầu báo cáo chuyển đổi trong hệ thống, nên không tạo story (constitution III).
- **SC-S08** (thông báo cho giáo vụ trong 1 phút): đưa vào acceptance S-US4.1, S-US4.4, cần thêm NFR đo độ trễ.

### Story có acceptance *(giả định)* cần người duyệt xác nhận
S-US1.5 (#3), S-US2.1 (#1), S-US2.3 (#4), S-US2.4 (#3), S-US2.9 (#3), S-US2.10 (#3), S-US2.13 (#2), S-US3.1 (#3), S-US3.6 (#1), S-US3.7 (#2), S-US3.8 (#3), S-US3.9 (#1), S-US4.3 (#3), S-US4.7 (#3), S-US5.1 (#2).

---

## Mâu thuẫn / chỗ thiếu trong spec (không tự sửa spec)

| ID | Vị trí trong spec | Vấn đề | Khuyến nghị |
|----|-------------------|--------|-------------|
| M-1 | FR-S05 so với FR-S22, US4 Acceptance 5 | FR-S05 nói "Học viên tiềm năng cho tới khi có ghi danh đầu tiên", nhưng FR-S22 tạo ghi danh "Chờ thanh toán" và US4 Acceptance 5 vẫn gọi người có ghi danh "Chờ thanh toán" là học viên tiềm năng. Không rõ trạng thái sau khi tự hủy ghi danh. | Sửa FR-S05 thành "cho tới khi có ghi danh đầu tiên chuyển Đang dùng"; ghi rõ hủy ghi danh "Chờ thanh toán" thì vẫn là học viên tiềm năng. |
| M-2 | FR-S25 so với FR-S20 | Bài mục đích "Cả hai" giao được cho học viên kèm tùy chọn xem đáp án, trong khi cùng bài/phiên bản đó có thể đang là test đầu vào công khai, làm lộ đáp án của test đầu vào (trái FR-S20, SC-S05). | Chọn một: cấm "cho xem đáp án" với bài mục đích Test đầu vào/Cả hai; hoặc cấm giao phiên bản đang là test công khai; hoặc bỏ mục đích "Cả hai". |
| M-3 | FR-S25 so với FR-S05, FR-S26 | "Giáo vụ giao được cho bất kỳ học viên nào" không loại học viên tiềm năng, nhưng FR-S05 không có "bài được giao" trong danh sách chức năng của học viên tiềm năng. FR-S26 nói "giáo viên phụ trách chấm", nhưng học viên chưa có giáo viên thì không ai chấm. | Nêu rõ giáo vụ chỉ giao cho học viên đang học, hoặc thêm vào FR-S05; quy định giáo vụ chấm khi người giao là giáo vụ hoặc học viên chưa có giáo viên. |
| M-4 | FR-S23, FR-S22 | Ghi danh chỉ "Đang dùng" khi có cả giáo viên và thanh toán đầu tiên. Nếu giáo vụ ghi nhận thanh toán trước khi phân công thì ghi danh vẫn "Chờ thanh toán" dù đã trả tiền; quy tắc tự hủy "khi chưa có thanh toán nào" khi đó không suy được từ trạng thái. | Hoặc chặn ghi nhận thanh toán khi ghi danh chưa có giáo viên, hoặc tự kích hoạt khi phân công nếu đã có thanh toán; ghi rõ trong FR-S23. |
| M-5 | Edge Case "đăng ký lại bằng cùng email", US1 Acceptance 4, FR-S03 | Không rõ khi đăng ký lại email chưa xác thực thì họ tên, ngày sinh, mật khẩu mới có ghi đè dữ liệu cũ không. Không rõ chủ tài khoản đã kích hoạt có nhận email báo "có người thử đăng ký bằng email của bạn" không. | Chốt: ghi đè dữ liệu khi tài khoản chưa xác thực (vì chưa ai chứng minh sở hữu email) hoặc chỉ gửi lại link. Quyết định có gửi email báo cho chủ tài khoản đã có không (thường nên gửi). |
| M-6 | FR-S04, Clarification Q4, FR-030 (001) | Luồng cho người dưới 16 tuổi đăng nhập được (thấy thông báo) và hệ thống gửi email, lưu dữ liệu trước khi có đồng ý người giám hộ. Clarification nói "chưa dùng được", FR-S04 lại cho đăng nhập. Reverse-engineering R2: hệ thống hiện chặn mọi email tới người thiếu đồng ý giám hộ, và mốc tuổi còn "chờ pháp lý trung tâm xác nhận". | Xác nhận với bộ phận pháp lý việc gửi email xác thực và lưu dữ liệu trước khi có đồng ý; ghi rõ email nào được phép gửi trong giai đoạn chờ. Ghi rõ thời điểm giáo vụ được thông báo (sau khi đăng ký hay sau khi xác thực). |
| M-7 | FR-S14, Key Entities "Cài đặt test đầu vào công khai" | Chưa rõ: (a) bài đã xuất bản nhưng chưa có lượt làm thì sửa trực tiếp hay vẫn tạo phiên bản; (b) phiên bản mới có phải xuất bản lại không; (c) cài đặt test công khai có tự chuyển sang phiên bản mới khi xuất bản không. | Bổ sung FR-S14: quy tắc phiên bản cho bài chưa có lượt làm, và hành vi của cài đặt test công khai khi có phiên bản mới. |
| M-8 | FR-S07, FR-S15, Edge Cases | Không quy định khi gỡ xuất bản bài đang là test đầu vào công khai. | Chặn gỡ xuất bản khi bài đang công khai, hoặc gỡ thì bỏ cài đặt và người dùng thấy "tạm chưa có bài test". |
| M-9 | FR-S12 so với FR-S09 | Danh sách lỗi chặn xuất bản thiếu: nhóm đọc thiếu đoạn văn hoặc không có câu con; câu thiếu nội dung; số lựa chọn ngoài khoảng 2–6/2–8. | Bổ sung các lỗi này vào FR-S12. |
| M-10 | FR-S15 | "Đã qua 30 ngày" không rõ tính từ lúc nộp hay lúc bắt đầu, và khi giáo vụ đổi sang bài công khai khác thì thời hạn có đặt lại không. "Cho phép làm lại sớm" không rõ dùng một lần hay vĩnh viễn. | Ghi rõ mốc tính (đề xuất: từ lúc nộp lượt gần nhất), hành vi khi đổi bài, và quyền làm lại sớm áp dụng cho một lượt. |
| M-11 | FR-S18 | "Giáo viên được giáo vụ giao chấm" không có user story, không có acceptance, không nói giáo viên được báo thế nào và thấy những dữ liệu nào của người làm (có thể là học viên tiềm năng không do giáo viên đó phụ trách). | Thêm acceptance vào US3 cho luồng giao chấm, thông báo cho giáo viên, và phạm vi dữ liệu giáo viên được xem. |
| M-12 | FR-S21, US4 | "Tối đa một yêu cầu đang mở" không rõ "Đã liên hệ" có tính là đang mở không. FR-S21 chỉ nói học viên tiềm năng gửi yêu cầu; không rõ học viên đang học có gửi được không. | Định nghĩa "đang mở" = Mới hoặc Đã liên hệ (đề xuất); ghi rõ phạm vi người gửi. |
| M-13 | FR-S09(d) | Số lần nghe tối đa không rõ được đếm ở hệ thống hay ở trình duyệt; tải lại trang có đặt lại số lần nghe không; xem trước có tính không. | Đếm ở hệ thống theo lượt làm (giống đồng hồ ở FR-S16), xem trước không giới hạn. |
| M-14 | FR-S05 | Danh sách chức năng của học viên tiềm năng không có "thông báo trong hệ thống", trong khi FR-S18 yêu cầu báo cho người làm khi có kết quả. Cũng không có xem/hủy ghi danh của mình (FR-S23). | Bổ sung "thông báo của mình" và "ghi danh của mình" vào danh sách FR-S05. |
| M-15 | FR-S07, Key Entities "Bài kiểm tra" (phạm vi) | Không rõ: giáo vụ có thấy/sửa bài riêng của giáo viên không; giáo viên khác có thấy không; giáo viên có tự xuất bản bài riêng không; giáo viên nhân bản bài thư viện chung thì bản sao thuộc phạm vi nào; bài riêng có được đưa vào thư viện chung không. | Bổ sung quy tắc phạm vi và quyền xuất bản cho bài riêng của giáo viên. |
| M-16 | FR-S22 so với Assumptions | "Nội dung hướng dẫn thanh toán do giáo vụ cấu hình" nhưng Assumptions nói một số mặc định chỉ đổi qua cấu hình triển khai, không có màn hình. Không rõ hướng dẫn thanh toán có màn hình cho giáo vụ không. | Chốt: có màn hình soạn nội dung cho giáo vụ (đúng chữ "giáo vụ cấu hình"), hay chỉ qua cấu hình triển khai. |
| M-17 | Edge Case "không bao giờ xác thực", constitution V | Tài khoản "Chờ xác thực email" chứa dữ liệu cá nhân nhưng spec không quy định thời gian lưu hay dọn dẹp. | Quy định thời hạn lưu (ví dụ xóa tài khoản chưa xác thực sau N ngày) hoặc ghi rõ là giữ vô hạn. |
| M-18 | FR-S18, US3 Acceptance 5 | Không rõ kênh thông báo cho người làm khi kết quả hoàn tất (trong hệ thống, email, hay cả hai). FR-S21 thì ghi rõ kênh. | Ghi rõ kênh (đề xuất: cả hai, như FR-S21). |
| M-19 | FR-S09, FR-S20, FR-S25 | "Giải thích đáp án tùy chọn" không nói hiển thị khi nào, cho ai. | Ghi rõ: chỉ hiện cùng đáp án đúng ở bài được giao khi người giao cho phép; không hiện ở bài test đầu vào. |
| M-20 | FR-S17, US3 | Chỉ có CEFR theo kỹ năng, không có mức tổng. Người dùng có thể mong một mức tổng để chọn gói. | Xác nhận không cần mức tổng, hoặc định nghĩa cách tính (ví dụ theo tổng phần trăm các câu đã chấm). |
| M-21 | FR-S09(c), FR-S16 | Câu tự luận có giới hạn số từ nhưng không nói vượt giới hạn thì chặn nộp hay chỉ cảnh báo. | Chốt hành vi (đề xuất: chỉ cảnh báo, người chấm thấy số từ). |

---

## Câu hỏi cho người duyệt
1. Chốt M-1 (trạng thái học viên tiềm năng khi có ghi danh "Chờ thanh toán") và M-4 (thứ tự thanh toán / phân công) vì ảnh hưởng mô hình trạng thái ở identity và catalog.
2. Chốt M-2 (lộ đáp án test đầu vào qua mục đích "Cả hai"), đây là rủi ro trực tiếp với SC-S05.
3. Chốt M-6 với pháp lý trước khi làm luồng dưới 16 tuổi.
4. Quyết định có làm luồng giao chấm cho giáo viên (M-11) trong bản demo hay chỉ giáo vụ chấm.

---

## Bổ sung 2026-11-25 (spec Session 2026-11-25, FR-S29–S32, FR-012 của 001)

**Duyệt**: người dùng duyệt cả nhóm M-1…M-21 (M-20 thay bằng FR-S17 mới) và 15 acceptance *(giả định)* ở trên ngày 2026-11-25.

#### S-US2.15 — Gán nhãn chẩn đoán cho câu hỏi (P4, P5) · FR-S29, FR-S12
1. Given người soạn đang sửa một câu, When chọn mức (A1–C2), loại kiến thức (Ngữ pháp / Từ vựng / Hiểu nghĩa) và một hoặc nhiều chủ đề, Then nhãn được tự lưu cùng bản nháp.
2. Given bài mục đích Test đầu vào hoặc Cả hai có câu thiếu mức, loại kiến thức hoặc chủ đề, When xuất bản, Then bị chặn và danh sách lỗi chỉ đúng câu thiếu.
3. Given bài mục đích Dạy học, When xuất bản khi có câu chưa gán nhãn, Then vẫn xuất bản được.
4. Given đang soạn, When xem thanh tổng, Then thấy số câu theo mức và theo chủ đề.

#### S-US2.16 — Quản lý danh mục chủ đề (P4) · FR-S29
1. Given giáo vụ, When thêm chủ đề "Giới từ", Then chủ đề có trong danh sách chọn của trình soạn.
2. Given đã có chủ đề cùng tên (không phân biệt hoa thường), When thêm lại, Then bị từ chối.
3. Given chủ đề đã gán cho câu, When giáo vụ ngừng dùng, Then câu cũ giữ nhãn, chủ đề không còn hiện để chọn mới; không có thao tác xóa.
4. Given giáo viên, When mở trình soạn, Then chọn được chủ đề nhưng không sửa được danh mục.

#### S-US3.11 — Đánh dấu từ không hiểu (P1, P2, P3) · FR-S30
1. Given đang làm bài, When chạm vào một từ trong câu hỏi, lựa chọn hoặc đoạn đọc, Then từ được tô và lưu; chạm lại thì bỏ đánh dấu.
2. Given đã nộp và đang xem kết quả, When đánh dấu thêm từ, Then được lưu và mức từ vựng cập nhật.
3. Given đánh dấu từ, When xem phản hồi của hệ thống, Then không có bất kỳ thông tin nào về đáp án đúng.
4. Given tải lại trang khi đang làm, When mở lại, Then các từ đã đánh dấu vẫn còn.

#### S-US3.12 — Xem chẩn đoán điểm yếu (P1, P3, P4, P5) · FR-S17, FR-S31, SC-S09
1. Given lượt test đầu vào đã nộp, When xem kết quả, Then thấy mức CEFR theo kỹ năng tính theo mức của câu (có thể "Dưới A1"), mức tổng tham khảo, tỷ lệ đúng theo Ngữ pháp / Từ vựng / Hiểu nghĩa.
2. Given người làm sai 3/4 câu chủ đề "Giới từ", When xem kết quả, Then "Giới từ — sai 3/4" nằm trong danh sách chủ đề yếu, sắp theo tỷ lệ sai.
3. Given chủ đề chỉ có 1 câu, When sai câu đó, Then không bị tính là chủ đề yếu.
4. Given người làm đã đánh dấu từ, When xem kết quả, Then thấy mức từ vựng ước lượng, tỷ lệ đúng câu Từ vựng và danh sách từ đã đánh dấu theo mức.
5. Given giáo viên phụ trách hoặc giáo vụ, When mở hồ sơ năng lực của học viên, Then khối "trình độ sơ bộ" có chủ đề yếu và mức từ vựng.

#### S-US4.8 — Một học viên một giáo viên (P4) · FR-S32, FR-006 (001)
1. Given học viên đã có giáo viên A, When giáo vụ tạo ghi danh mới hoặc học viên tự ghi danh, Then ghi danh mới có giáo viên A; giáo vụ không chọn được giáo viên khác cho riêng ghi danh này.
2. Given học viên có 2 ghi danh chưa hủy, When giáo vụ đổi sang giáo viên B kèm lý do, Then cả hai ghi danh chuyển B, lịch sử ghi đủ, buổi tương lai với A bị hủy hệ thống và ba người được báo.
3. Given học viên chưa có giáo viên và có ghi danh tự đăng ký, When giáo vụ phân công giáo viên, Then áp cho mọi ghi danh chưa hủy của học viên.

#### S-001.12 — Vào phòng học bằng link phòng họp của giáo viên (P3, P5) · FR-012 (001)
1. Given hệ thống cấu hình phòng học bằng link ngoài, When giáo viên nhập link `https://…` trong hồ sơ, Then link được lưu; link không phải `https://` bị từ chối.
2. Given trong khung giờ mở phòng, When giáo viên hoặc học viên của buổi bấm "Vào phòng", Then link mở ở thẻ mới.
3. Given giáo viên chưa nhập link, When bấm "Vào phòng", Then thấy "Giáo viên chưa cài link phòng học".
4. Given người không thuộc buổi hoặc ngoài khung giờ, When gọi vào phòng, Then không nhận được link.

| FR | Story |
|----|-------|
| FR-S29 | S-US2.15, S-US2.16 |
| FR-S30 | S-US3.11 |
| FR-S31 | S-US3.12 |
| FR-S32 | S-US4.8 |
| FR-012 (001, sửa) | S-001.12 |
