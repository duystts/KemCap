# Feature Specification: Tự đăng ký, test thử trình độ và công cụ soạn bài kiểm tra

**Feature Branch**: `002-self-signup-placement-test`

**Created**: 2026-11-19

**Status**: Draft

**Input**: User description: "Từ giờ sinh viên có thể truy cập để làm bài test thử trình độ và quyết định xem có nên đăng ký không, nên có thể tự tạo tài khoản chứ không bắt buộc tài khoản phải do giáo vụ cấp. Người quản lý web tạo được các bài test nhanh; thêm công cụ soạn bài test thân thiện với người ra đề, dùng được cho cả dạy học lẫn test trình độ: dễ tạo câu trắc nghiệm, tự luận, bài nghe. Sau test, người học chọn tư vấn hoặc đăng ký học luôn. Tự đăng ký phải xác thực email."

**Quan hệ với feature 001**: mở rộng `specs/001-personalized-english-tutoring`. Feature này sửa FR-002 của 001 (tài khoản học viên không còn chỉ do giáo vụ tạo/mời) và bổ sung cho FR-016 (kết quả test thử chỉ là trình độ sơ bộ, kiểm tra đầu vào chính thức vẫn do giáo viên ghi). Các quy tắc khác của 001 giữ nguyên: đồng ý xử lý dữ liệu (FR-030), ghi danh "Chờ thanh toán" (FR-024/025), ẩn danh hóa (FR-031).

## Clarifications

### Session 2026-11-19

- Q: Chấm bài test thử và nguồn câu hỏi? → A: Giáo vụ soạn đề trong hệ thống bằng công cụ soạn thân thiện (trắc nghiệm, tự luận, bài nghe), dùng cho cả test trình độ lẫn dạy học.
- Q: Sau test người dùng làm gì? → A: Chọn yêu cầu tư vấn hoặc đăng ký gói luôn.
- Q: Có bắt xác thực email khi tự đăng ký? → A: Có, qua link email.
- Q: Người dưới 16 tuổi tự đăng ký xử lý thế nào? → A: Tài khoản được tạo nhưng chưa dùng được cho tới khi giáo vụ ghi nhận đồng ý của người giám hộ (giữ quy tắc FR-030 của 001).

### Session 2026-11-19 (bước stories, M-1…M-21)

Các mục dưới đây do Claude tự chốt theo ủy quyền của người dùng ngày 2026-11-19, chờ người dùng review. Nguồn: `aidlc/stories.md` mục mâu thuẫn.

- M-1: "Học viên tiềm năng" kéo dài tới khi có ghi danh đầu tiên chuyển **Đang dùng**. Có ghi danh "Chờ thanh toán", hoặc đã hủy ghi danh đó, vẫn là học viên tiềm năng.
- M-2: chỉ bài mục đích **Dạy học** mới giao được kèm "cho xem đáp án". Bài mục đích Test đầu vào hoặc Cả hai không bao giờ lộ đáp án.
- M-3: giáo vụ giao bài được cho mọi học viên, kể cả học viên tiềm năng. Câu tự luận do người giao chấm; giáo vụ chấm được mọi bài.
- M-4: chặn ghi nhận thanh toán cho ghi danh chưa có giáo viên phụ trách. Giáo vụ phải phân công trước.
- M-5: đăng ký lại bằng email đang chờ xác thực thì ghi đè họ tên, ngày sinh, mật khẩu và gửi link mới. Email đã thuộc tài khoản hoạt động thì gửi cho chủ email một thư báo "có người vừa đăng ký bằng email của bạn", kèm link đăng nhập và quên mật khẩu. Phản hồi trên màn hình luôn giống nhau.
- M-6: theo phương án A đã chốt. Email xác thực được gửi cho cả người dưới 16 tuổi, vì đây là email giao dịch do chính họ yêu cầu. Giáo vụ được báo sau khi email đã xác thực. Người dưới 16 tuổi đăng nhập chỉ nhận thông báo chờ, không có phiên làm việc. Mốc tuổi vẫn chờ pháp lý trung tâm xác nhận, như 001.
- M-7: mọi lần xuất bản đều tạo phiên bản mới, kể cả khi bài chưa có lượt làm. Test đầu vào công khai luôn dùng phiên bản đã xuất bản mới nhất của bài được chọn; lượt đang làm giữ phiên bản cũ.
- M-8: chặn gỡ xuất bản bài đang là test đầu vào công khai. Phải đổi hoặc bỏ cài đặt trước.
- M-9: bổ sung lỗi chặn xuất bản vào FR-S12.
- M-10: 30 ngày tính từ lúc nộp lượt test đầu vào gần nhất. Đổi bài công khai không đặt lại thời hạn. Quyền làm lại sớm dùng cho một lượt.
- M-11: có luồng giáo vụ giao giáo viên chấm bài test đầu vào. Giáo viên nhận thông báo và chỉ thấy lượt làm đó (họ tên người làm và bài làm), không thấy dữ liệu khác.
- M-12: "đang mở" gồm Mới và Đã liên hệ. Mọi học viên (tiềm năng hoặc đang học) đều gửi được yêu cầu tư vấn.
- M-13: số lần nghe được đếm ở hệ thống theo lượt làm, tải lại trang không đặt lại. Xem trước không giới hạn.
- M-14: học viên tiềm năng dùng được thêm: thông báo của mình, ghi danh của mình, bài được giao.
- M-15: bài riêng của giáo viên chỉ người soạn và giáo vụ thấy. Giáo viên tự xuất bản bài riêng để giao. Nhân bản bài thư viện thì thành bài riêng của người nhân bản. Giáo vụ nhân bản được bài riêng vào thư viện chung.
- M-16: hướng dẫn thanh toán thủ công lấy từ cấu hình triển khai, không có màn hình soạn.
- M-17: không tự dọn tài khoản chưa xác thực trong feature này. Tài khoản đó vẫn xử lý được qua yêu cầu xóa dữ liệu (FR-031). Tự dọn để GĐ2.
- M-18: thông báo kết quả hoàn tất qua cả email và trong hệ thống.
- M-19: giải thích đáp án chỉ hiện cùng đáp án đúng ở bài được giao có "cho xem đáp án".
- M-20: ngoài mức theo kỹ năng, có thêm **mức tổng tham khảo** tính từ tổng phần trăm các câu đã chấm, dùng cùng bảng ngưỡng.
- M-21: vượt giới hạn số từ chỉ cảnh báo, không chặn nộp. Người chấm thấy số từ.

### Session 2026-11-25 (sau góp ý của giảng viên ở buổi demo tiến độ)

Người dùng chốt; thay thế các mục mâu thuẫn ở trên (M-20) và FR-S17, FR-S22, FR-S23 bản cũ.

- Q: Một học viên có thể học nhiều giáo viên theo từng gói không? → A: Không. Mỗi học viên có **một giáo viên phụ trách duy nhất** cho mọi gói, không phân giáo viên theo giá gói, để chất lượng dạy đồng bộ và một người nắm toàn bộ tiến độ. Áp dụng cả cho ghi danh do giáo vụ tạo (sửa FR-006 của 001) và ghi danh tự đăng ký.
- Q: Đánh giá trình độ và điểm yếu có dùng AI không? → A: Không dùng AI (chi phí token). Đánh giá theo luật dựa trên **nhãn của từng câu hỏi** do người soạn gán: mức CEFR của câu, loại kiến thức (Ngữ pháp: làm được nhờ cấu trúc dù không hiểu hết nghĩa / Từ vựng / Hiểu nghĩa: phải hiểu cả câu hoặc đoạn) và chủ đề (ví dụ giới từ, hiện tại hoàn thành, quá khứ đơn). Kết quả phải chỉ ra được học viên yếu ngữ pháp hay từ vựng và yếu ở chủ đề nào.
- Q: Học viên đánh dấu từ không hiểu khi nào? → A: **Cả hai**: trong lúc làm bài và sau khi xem kết quả. Từ đánh dấu dùng để ước lượng mức từ vựng theo CEFR.
- Q: Bài test đầu vào có bắt buộc gán nhãn mức cho mọi câu không? → A: Có, bắt buộc khi xuất bản bài có mục đích Test đầu vào (hoặc Cả hai). Bảng ngưỡng phần trăm chỉ còn là cách tính dự phòng cho bài Dạy học chưa gán mức.
- Q: Lộ trình cá nhân có sinh tự động từ kết quả test không? → A: Có, nhưng ở **feature sau (003)**, theo luật, giáo viên duyệt. Feature này chỉ cần xuất kết quả chẩn đoán có cấu trúc đủ cho 003 dùng.

### Session 2026-11-29 (sau review U8)

Lead chốt theo review U8; làm rõ, không đổi phạm vi.

- U8 (review F1): FR-S26 "điểm từng câu" với bài mục đích **Cả hai** được giao chỉ áp dụng cho **câu tự luận**. Câu trắc nghiệm của bài Cả hai không trả điểm từng câu cho học viên (như test đầu vào), vì biết câu nào đúng là suy ra được đáp án, trái M-2. Điểm theo kỹ năng và điểm thang 0–10 vẫn trả. Bài Dạy học giữ điểm từng câu.
- U8 (review F4): người chấm câu tự luận của bài được giao là **giáo vụ hoặc giáo viên đang phụ trách học viên** (theo FR-S32, một giáo viên phụ trách), thay cho "người giao" ở M-3 và FR-S25. Đổi giáo viên thì giáo viên mới tiếp quản việc chấm. Hủy lần giao: giáo vụ, hoặc người giao khi còn phụ trách học viên.
- Convergence (T255, FR-S18): giáo vụ và người chấm (giáo viên được giao chấm; với bài được giao: giáo viên đang phụ trách) **được chấm lại câu tự luận của lượt đã hoàn tất**. Nếu lần chấm lại làm **điểm thay đổi** (điểm câu đó hoặc điểm thang 0–10), học viên được báo "kết quả đã được cập nhật" qua email và trong hệ thống, mỗi lần chấm lại đổi điểm là một thông báo riêng; điểm không đổi (ví dụ chỉ sửa nhận xét) thì không báo; học viên đã ẩn danh thì không báo.
- Convergence (T254, FR-S10, FR-S18): câu **tự luận bỏ trống** (không có câu trả lời hoặc chỉ có khoảng trắng) được **0 điểm ngay khi nộp** và **không vào hàng đợi chấm**: không có gì để chấm, nên lượt chỉ có tự luận bỏ trống được hoàn tất ngay như lượt chỉ có trắc nghiệm. Người chấm vẫn thấy câu đó (điểm 0, "Không trả lời") ở màn chấm.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Người ngoài tự tạo tài khoản và xác thực email (Priority: P1)

Một người đang tìm hiểu (học viên tiềm năng) vào trang web, bấm "Đăng ký", nhập họ tên, email, ngày sinh, mật khẩu và tích đồng ý điều khoản cùng chính sách dữ liệu. Hệ thống gửi email chứa link xác thực. Sau khi bấm link, người đó đăng nhập được với tư cách học viên tiềm năng: chưa có ghi danh, chưa có giáo viên phụ trách, chưa đặt lịch được.

**Why this priority**: mọi bước sau (làm test, xin tư vấn, đăng ký học) đều cần tài khoản. Không có bước này thì người ngoài vẫn phải chờ giáo vụ cấp tài khoản như hiện nay.

**Independent Test**: dùng một email chưa có trong hệ thống để đăng ký, mở link trong email, đăng nhập và thấy trang chào của học viên tiềm năng.

**Acceptance Scenarios**:

1. **Given** email chưa có trong hệ thống, **When** người dùng điền đủ thông tin, tích đồng ý và gửi, **Then** tài khoản được tạo ở trạng thái "Chờ xác thực email", email xác thực được gửi, và chưa đăng nhập được cho tới khi xác thực.
2. **Given** tài khoản đang chờ xác thực, **When** người dùng bấm link còn hạn, **Then** tài khoản chuyển sang hoạt động và người dùng đăng nhập được.
3. **Given** link đã hết hạn hoặc đã dùng, **When** người dùng bấm link, **Then** hệ thống báo link không còn hiệu lực và cho phép gửi lại email xác thực.
4. **Given** email đã thuộc một tài khoản (do giáo vụ tạo hoặc tự đăng ký), **When** người dùng đăng ký bằng email đó, **Then** hệ thống không tạo tài khoản mới và hiển thị một thông báo chung kèm gợi ý đăng nhập hoặc quên mật khẩu. Thông báo này không tiết lộ email đã tồn tại cho người lạ.
5. **Given** người đăng ký dưới 16 tuổi theo ngày sinh khai, **When** gửi đăng ký, **Then** hệ thống xử lý theo quy tắc ở FR-S04.

---

### User Story 2 - Giáo vụ soạn bài kiểm tra bằng công cụ thân thiện (Priority: P1)

Giáo vụ (người quản lý web) mở thư viện bài kiểm tra, tạo bài mới, đặt tên, mô tả và thời gian làm bài, rồi thêm câu hỏi. Có các loại câu: trắc nghiệm một đáp án, trắc nghiệm nhiều đáp án, tự luận (trả lời bằng văn bản) và nhóm câu nghe (một đoạn âm thanh kèm nhiều câu hỏi bên dưới). Mỗi câu được gắn kỹ năng và số điểm. Người soạn kéo thả để sắp xếp, nhân bản câu hoặc cả bài, xem trước đúng như người làm bài thấy, lưu nháp rồi mới xuất bản.

**Why this priority**: không có bài test thì người tự đăng ký không có gì để làm. Bài test cũng phải do trung tâm tự soạn và sửa được, không phụ thuộc lập trình viên.

**Independent Test**: tạo một bài có đủ 4 loại câu, xem trước, xuất bản, rồi thấy bài ở trạng thái "Đã xuất bản" trong thư viện.

**Acceptance Scenarios**:

1. **Given** giáo vụ đang soạn một bài nháp, **When** thêm câu trắc nghiệm một đáp án với 2–6 lựa chọn và đánh dấu đúng một đáp án, **Then** câu được lưu. Nếu chưa đánh dấu đáp án đúng, hệ thống chỉ rõ câu bị thiếu.
2. **Given** câu trắc nghiệm nhiều đáp án, **When** người soạn đánh dấu từ 1 đáp án đúng trở lên, **Then** câu được lưu kèm cách chấm theo FR-S10.
3. **Given** nhóm câu nghe, **When** người soạn tải lên tệp âm thanh hợp lệ và thêm các câu con, **Then** người soạn nghe thử được ngay trong trình soạn, và các câu con hiển thị dưới đoạn nghe.
4. **Given** bài nháp có lỗi (câu chưa có đáp án đúng, nhóm nghe chưa có âm thanh, bài chưa có câu nào), **When** bấm Xuất bản, **Then** hệ thống chặn và liệt kê từng lỗi kèm chỗ cần sửa.
5. **Given** một bài bất kỳ, **When** bấm Nhân bản, **Then** có một bản nháp mới với đủ câu hỏi, đáp án và âm thanh, sửa độc lập với bài gốc.
6. **Given** bài đã xuất bản và đã có người làm, **When** người soạn muốn sửa, **Then** hệ thống tạo phiên bản nháp mới. Các lượt làm cũ giữ nguyên đề và kết quả theo phiên bản họ đã làm.
7. **Given** bài nháp, **When** bấm Xem trước, **Then** người soạn thấy và làm thử được như người làm bài, nhưng không có lượt làm nào được ghi nhận.

---

### User Story 3 - Học viên tiềm năng làm test thử và xem trình độ sơ bộ (Priority: P1)

Người đã tự đăng ký và xác thực email mở mục "Test thử trình độ" và làm bài test đầu vào công khai mà giáo vụ đang chọn. Bài có đồng hồ đếm ngược. Khi nộp bài, phần trắc nghiệm được chấm ngay. Người làm thấy trình độ CEFR sơ bộ theo từng kỹ năng đã có câu tự chấm. Kỹ năng có câu tự luận hiển thị "Đang chờ chấm" cho tới khi giáo vụ hoặc giáo viên chấm xong.

**Why this priority**: đây là giá trị chính người dùng yêu cầu: biết trình độ trước khi quyết định đăng ký học.

**Independent Test**: với một bài test đầu vào công khai đã xuất bản, một tài khoản tự đăng ký làm bài, nộp, và thấy kết quả CEFR theo kỹ năng.

**Acceptance Scenarios**:

1. **Given** có một bài đang được đặt làm test đầu vào công khai, **When** học viên tiềm năng bấm "Bắt đầu", **Then** một lượt làm bài bắt đầu và đồng hồ chạy theo thời gian của bài.
2. **Given** lượt làm đang dở, **When** người làm tải lại trang hoặc mất mạng rồi vào lại trong thời gian làm bài, **Then** các câu đã trả lời vẫn còn và đồng hồ tiếp tục, không đặt lại.
3. **Given** hết giờ, **When** người làm chưa bấm nộp, **Then** hệ thống tự nộp các câu đã trả lời.
4. **Given** bài đã nộp, **When** người làm xem kết quả, **Then** thấy điểm và mức CEFR sơ bộ của từng kỹ năng có câu tự chấm, kèm ghi chú rằng đây là kết quả sơ bộ, chưa phải kiểm tra đầu vào chính thức. Đáp án đúng không được hiển thị.
5. **Given** bài có câu tự luận, **When** giáo vụ hoặc giáo viên chấm xong, **Then** kết quả kỹ năng đó được cập nhật và người làm nhận thông báo.
6. **Given** người làm đã nộp một lượt, **When** muốn làm lại trước thời hạn ở FR-S15, **Then** hệ thống báo ngày được làm lại và vẫn cho xem kết quả gần nhất.
7. **Given** chưa có bài nào được đặt làm test đầu vào công khai, **When** học viên tiềm năng mở mục test, **Then** thấy thông báo tạm chưa có bài test, kèm nút yêu cầu tư vấn.

---

### User Story 4 - Sau test: yêu cầu tư vấn hoặc đăng ký học luôn (Priority: P2)

Ở trang kết quả (hoặc bất cứ lúc nào từ trang chào), học viên tiềm năng chọn một trong hai. Thứ nhất là "Yêu cầu tư vấn": để lại số điện thoại, khung giờ tiện liên hệ, ghi chú; giáo vụ nhận thông báo và liên hệ. Thứ hai là "Đăng ký học": chọn khóa học và gói học đang mở bán, xác nhận; hệ thống tạo ghi danh ở trạng thái "Chờ thanh toán" kèm hướng dẫn thanh toán thủ công. Giáo vụ được thông báo để xác nhận, phân công giáo viên và ghi nhận thanh toán như quy trình hiện có.

**Why this priority**: biến người làm test thành học viên. Bước này cần US1 và nên đi sau US3, nhưng vẫn kiểm thử độc lập được (người dùng có thể xin tư vấn mà không làm test).

**Independent Test**: một tài khoản tự đăng ký gửi yêu cầu tư vấn và giáo vụ thấy yêu cầu trong danh sách. Một tài khoản khác đăng ký một gói và giáo vụ thấy ghi danh "Chờ thanh toán" chưa có giáo viên.

**Acceptance Scenarios**:

1. **Given** học viên tiềm năng, **When** gửi yêu cầu tư vấn, **Then** giáo vụ nhận thông báo (trong hệ thống và email), yêu cầu xuất hiện trong danh sách "Yêu cầu tư vấn" kèm kết quả test gần nhất nếu có.
2. **Given** giáo vụ xử lý yêu cầu, **When** đánh dấu "Đã liên hệ" hoặc "Đã đóng" kèm ghi chú, **Then** trạng thái được lưu, ghi lại người xử lý và thời điểm.
3. **Given** học viên tiềm năng chọn một gói đang mở bán, **When** xác nhận đăng ký, **Then** ghi danh được tạo ở trạng thái "Chờ thanh toán" với học phí bằng giá gói lúc đăng ký, chưa có giáo viên phụ trách. Người dùng thấy hướng dẫn thanh toán và giáo vụ được thông báo.
4. **Given** ghi danh tự đăng ký đang "Chờ thanh toán" và chưa có giáo viên, **When** giáo vụ phân công giáo viên và ghi nhận thanh toán đầu tiên, **Then** ghi danh chuyển "Đang dùng" theo quy tắc hiện có và học viên đặt lịch được với giáo viên phụ trách.
5. **Given** học viên tiềm năng đã có một ghi danh tự đăng ký đang "Chờ thanh toán", **When** đăng ký thêm gói khác, **Then** hệ thống chặn và gợi ý liên hệ giáo vụ (tránh tạo nhiều ghi danh treo).
6. **Given** ghi danh tự đăng ký chưa thanh toán, **When** học viên tự hủy trước khi có thanh toán, **Then** ghi danh chuyển "Đã hủy" và giáo vụ được thông báo.

---

### User Story 5 - Giáo viên giao bài kiểm tra cho học viên trong dạy học (Priority: P3)

Giáo viên chọn một bài đã xuất bản trong thư viện (hoặc tự soạn bài riêng) và giao cho một học viên mình phụ trách, có hạn làm tùy chọn. Học viên làm bài giống luồng test thử. Phần trắc nghiệm tự chấm, phần tự luận giáo viên chấm. Kết quả quy ra thang 0–10 và hiện trong trang tiến bộ của học viên.

**Why this priority**: người dùng muốn công cụ soạn đề dùng được cho cả dạy học. Phần này dựa trên US2, US3 và không chặn luồng tuyển sinh.

**Independent Test**: giáo viên giao một bài cho học viên được phân công; học viên làm và nộp; giáo viên chấm câu tự luận; cả hai thấy điểm 0–10.

**Acceptance Scenarios**:

1. **Given** giáo viên phụ trách học viên A, **When** giao một bài đã xuất bản cho A với hạn làm, **Then** A nhận thông báo và thấy bài trong danh sách "Bài kiểm tra được giao".
2. **Given** giáo viên không phụ trách học viên B, **When** cố giao bài hoặc xem kết quả của B, **Then** hệ thống từ chối.
3. **Given** A nộp sau hạn, **When** nộp, **Then** bài vẫn được nhận nhưng đánh dấu trễ.
4. **Given** A đã nộp bài có câu tự luận, **When** giáo viên chấm từng câu tự luận (điểm và nhận xét), **Then** tổng điểm quy về thang 0–10 được cập nhật, A thấy điểm, nhận xét và (theo lựa chọn của người giao) đáp án đúng.

---

### Edge Cases

- Người dùng đăng ký nhưng không bao giờ xác thực: tài khoản giữ trạng thái "Chờ xác thực email", không đăng nhập được. Người dùng có thể đăng ký lại bằng cùng email để nhận link mới; hệ thống không tạo tài khoản trùng.
- Một người bấm gửi lại email xác thực liên tục: hệ thống giới hạn tần suất gửi (FR-S03).
- Có nhiều đăng ký liên tục từ cùng một nguồn (bot): hệ thống giới hạn tần suất đăng ký và không tiết lộ email nào đã tồn tại.
- Giáo vụ đổi bài test đầu vào công khai sang bài khác trong khi có người đang làm dở: lượt làm dở vẫn hoàn thành theo bài cũ.
- Giáo vụ gỡ xuất bản bài đang được giao cho học viên: các lượt đã giao vẫn làm được tới hạn; bài không giao mới được nữa.
- Tệp âm thanh không phát được trên thiết bị người làm: người làm vẫn trả lời và nộp được, có nút báo lỗi âm thanh gắn vào lượt làm để người chấm biết.
- Người làm mở bài ở hai thẻ trình duyệt: chỉ có một lượt làm; câu trả lời lưu sau cùng được giữ.
- Kỹ năng không có câu nào trong bài (ví dụ Nói): kết quả hiển thị "Chưa đánh giá" cho kỹ năng đó, không suy ra mức.
- Học viên tiềm năng yêu cầu xóa dữ liệu: áp dụng ẩn danh hóa của FR-031 (001). Bài làm, câu tự luận và yêu cầu tư vấn cũng bị xóa nội dung định danh.
- Giáo vụ tạo tài khoản cho một người đã tự đăng ký trước đó: hệ thống báo email đã tồn tại và mở hồ sơ hiện có thay vì tạo mới.

## Requirements *(mandatory)*

### Functional Requirements

**Tự đăng ký tài khoản**

- **FR-S01**: Người chưa có tài khoản MUST tự đăng ký được tài khoản học viên bằng họ tên, email, ngày sinh, mật khẩu, kèm đồng ý điều khoản và chính sách dữ liệu ngay lúc đăng ký (lưu phiên bản và thời điểm như FR-030 của 001). Số điện thoại không bắt buộc. Tài khoản do giáo vụ tạo hoặc mời vẫn hoạt động như cũ; FR-002 của 001 được sửa thành: "Tài khoản giáo viên do giáo vụ tạo hoặc mời; tài khoản học viên do giáo vụ tạo/mời hoặc học viên tự đăng ký."
- **FR-S02**: Tài khoản tự đăng ký MUST xác thực email qua link dùng một lần trước khi đăng nhập được. Link hết hạn sau 24 giờ. Người dùng gửi lại được link mới, và link cũ mất hiệu lực khi có link mới.
- **FR-S03**: Hệ thống MUST chống lạm dụng đăng ký: không tiết lộ một email đã tồn tại hay chưa (phản hồi giống nhau cho mọi trường hợp hợp lệ về định dạng), giới hạn số lần đăng ký và số lần gửi lại email xác thực theo nguồn truy cập và theo email trong một khoảng thời gian.
- **FR-S04**: Người tự đăng ký dưới 16 tuổi (tính theo ngày sinh khai, tại thời điểm đăng ký) phải có đồng ý của cha mẹ/người giám hộ theo FR-030 của 001. Sau khi xác thực email, tài khoản ở trạng thái "Chờ đồng ý người giám hộ": đăng nhập chỉ thấy thông báo hướng dẫn (trung tâm sẽ liên hệ phụ huynh), không làm test, không gửi yêu cầu nào khác. Giáo vụ MUST thấy các tài khoản này trong danh sách chờ và nhận thông báo; khi giáo vụ ghi nhận đồng ý của người giám hộ (đúng thông tin như FR-030), tài khoản chuyển "Học viên tiềm năng" và người dùng được báo qua email.
- **FR-S05**: Tài khoản tự đăng ký đã xác thực MUST có trạng thái "Học viên tiềm năng" cho tới khi có ghi danh đầu tiên chuyển Đang dùng. Ghi danh "Chờ thanh toán" hoặc đã hủy không làm mất trạng thái này. Học viên tiềm năng chỉ dùng được: trang chào, test thử trình độ, kết quả test của mình, bài được giao, yêu cầu tư vấn, đăng ký và hủy ghi danh tự đăng ký của mình, thông báo của mình, hồ sơ cá nhân và các quyền dữ liệu cá nhân. Học viên tiềm năng không đặt lịch được và không thấy dữ liệu của người khác.
- **FR-S06**: Giáo vụ MUST thấy học viên tự đăng ký trong danh sách học viên, lọc được theo nguồn ("Tự đăng ký" / "Giáo vụ tạo") và theo trạng thái (Chờ xác thực, Tiềm năng, Đang học…), và xem được kết quả test, yêu cầu tư vấn, ghi danh của từng người.

**Công cụ soạn bài kiểm tra**

- **FR-S07**: Giáo vụ MUST tạo, sửa, nhân bản, lưu nháp, xuất bản, gỡ xuất bản (không xóa vĩnh viễn bài đã có lượt làm) các bài kiểm tra trong thư viện chung. Giáo viên MUST tạo được bài riêng để giao cho học viên mình phụ trách, và dùng được mọi bài đã xuất bản trong thư viện chung. Chỉ giáo vụ đặt được một bài làm test đầu vào công khai.
- **FR-S08**: Mỗi bài kiểm tra MUST có: tên, mô tả/hướng dẫn, thời gian làm bài (phút; tùy chọn với bài dạy học), danh sách phần và câu theo thứ tự, mục đích (Test đầu vào / Dạy học / Cả hai), trạng thái (Nháp / Đã xuất bản / Gỡ xuất bản), phiên bản.
- **FR-S09**: Các loại câu MUST hỗ trợ: (a) trắc nghiệm một đáp án, 2–6 lựa chọn; (b) trắc nghiệm nhiều đáp án, 2–8 lựa chọn; (c) tự luận trả lời văn bản, có giới hạn số từ tùy chọn và hướng dẫn chấm (chỉ người chấm thấy); (d) nhóm câu nghe: một tệp âm thanh, số lần nghe tối đa tùy chọn, chứa các câu con loại (a), (b) hoặc (c). Mỗi câu có nội dung, kỹ năng (Nghe, Nói, Đọc, Viết, Ngữ pháp/Từ vựng), điểm (số dương), giải thích đáp án tùy chọn, và **nhãn chẩn đoán** theo FR-S29. Câu đọc hiểu dùng một đoạn văn chung cho nhiều câu con (nhóm câu đọc), tương tự nhóm câu nghe.
- **FR-S10**: Trắc nghiệm một đáp án: đúng thì được đủ điểm, sai được 0. Trắc nghiệm nhiều đáp án: chỉ được đủ điểm khi chọn đúng toàn bộ đáp án đúng và không chọn đáp án sai, còn lại 0. Hệ thống MUST tự chấm hai loại này ngay khi nộp; câu tự luận chờ chấm tay.
- **FR-S11**: Trình soạn MUST hỗ trợ: thêm câu bằng một thao tác theo loại, sửa trực tiếp tại chỗ, kéo thả sắp xếp câu và lựa chọn, nhân bản câu, xóa câu (có hoàn tác trong phiên soạn), tự động lưu nháp, xem trước như người làm bài, kiểm tra lỗi trước khi xuất bản (FR-S12), và hiển thị tổng điểm theo kỹ năng trong lúc soạn. Thứ tự lựa chọn có thể đặt là xáo trộn khi làm bài.
- **FR-S12**: Hệ thống MUST chặn xuất bản bài có lỗi và liệt kê từng lỗi: bài không có câu; câu thiếu nội dung, kỹ năng hoặc điểm; câu trắc nghiệm thiếu đáp án đúng, có lựa chọn trống hoặc trùng, hoặc số lựa chọn ngoài khoảng cho phép; câu một đáp án có nhiều hơn một đáp án đúng; nhóm nghe thiếu âm thanh hoặc không có câu con; nhóm đọc thiếu đoạn văn hoặc không có câu con; bài test đầu vào thiếu thời gian làm bài; bài có mục đích Test đầu vào hoặc Cả hai có câu thiếu mức CEFR, loại kiến thức hoặc chủ đề (FR-S29); bảng ngưỡng CEFR không tăng dần. Hệ thống MUST chặn gỡ xuất bản bài đang là test đầu vào công khai.
- **FR-S13**: Tệp âm thanh MUST là mp3, m4a, wav hoặc webm, mỗi tệp ≤ 20 MB (cùng giới hạn tệp của 001). Tệp được lưu qua dịch vụ lưu trữ tệp thay thế được bằng cấu hình (FR-029 của 001).
- **FR-S14**: Mỗi lần xuất bản MUST tạo một phiên bản mới, cố định nội dung. Sửa bài đã xuất bản thì làm trên bản nháp mới, chỉ có hiệu lực khi xuất bản lại. Lượt làm, kết quả và việc chấm luôn gắn với đúng phiên bản đã làm. Test đầu vào công khai dùng phiên bản đã xuất bản mới nhất của bài được chọn.

**Test thử trình độ**

- **FR-S15**: Tại mỗi thời điểm có tối đa một bài (đã xuất bản, mục đích Test đầu vào) được đặt làm test đầu vào công khai. Học viên tiềm năng và học viên đang học MUST làm được bài này. Mỗi tài khoản được bắt đầu lượt mới khi lượt trước đã nộp và đã qua 30 ngày tính từ lúc nộp lượt test đầu vào gần nhất (mức mặc định, đổi được qua cấu hình triển khai; đổi bài công khai không đặt lại thời hạn). Giáo vụ MUST cho phép một tài khoản làm lại sớm được, mỗi lần cho phép dùng cho một lượt.
- **FR-S16**: Lượt làm MUST lưu câu trả lời liên tục, giữ nguyên đồng hồ khi tải lại trang hoặc vào lại, tự nộp khi hết giờ, và chỉ có một lượt đang mở cho mỗi người với mỗi bài/lần giao. Thời gian được tính ở phía hệ thống, không theo đồng hồ máy người làm.
- **FR-S17**: Với mỗi kỹ năng có câu trong bài, kết quả MUST gồm điểm đạt / điểm tối đa và mức CEFR. Bài test đầu vào tính mức theo **mức của câu** (FR-S29): mức của kỹ năng là mức cao nhất mà người làm đạt tỷ lệ đúng tối thiểu ở mức đó và mọi mức thấp hơn (ngưỡng mặc định 70%, đổi được qua cấu hình triển khai); không đạt ở A1 thì ghi "Dưới A1". Bài chưa gán mức cho mọi câu (chỉ có thể là bài Dạy học) dùng bảng ngưỡng phần trăm dự phòng (dưới 20% → A1, 20–39% → A2, 40–59% → B1, 60–74% → B2, 75–89% → C1, từ 90% → C2, người soạn sửa được). Kỹ năng còn câu tự luận chưa chấm hiển thị "Đang chờ chấm"; kỹ năng không có câu hiển thị "Chưa đánh giá". Kết quả MUST có thêm mức tổng tham khảo, tính theo cùng quy tắc trên tất cả câu đã chấm, và phần chẩn đoán theo FR-S31.
- **FR-S18**: Câu tự luận của bài test đầu vào MUST được giáo vụ chấm, hoặc giáo viên được giáo vụ giao chấm (điểm từ 0 tới điểm tối đa của câu, kèm nhận xét tùy chọn). Người làm MUST nhận thông báo (email và trong hệ thống) khi kết quả hoàn tất.
- **FR-S19**: Kết quả test thử MUST được ghi vào hồ sơ năng lực của học viên dưới dạng "trình độ sơ bộ (test thử)", có nguồn và ngày làm. Kết quả này không thay kiểm tra đầu vào chính thức do giáo viên phụ trách ghi (FR-016 của 001); khi có kiểm tra chính thức thì kiểm tra chính thức là nguồn chính. Giáo viên phụ trách xem được kết quả test thử và bài làm của học viên mình.
- **FR-S20**: Người làm MUST thấy kết quả theo kỹ năng và câu trả lời của mình, nhưng không thấy đáp án đúng của bài test đầu vào (để giữ giá trị của đề).

**Sau test: tư vấn hoặc đăng ký**

- **FR-S21**: Học viên tiềm năng MUST gửi được yêu cầu tư vấn (số điện thoại bắt buộc nếu chưa có trong hồ sơ, khung giờ liên hệ mong muốn, ghi chú). Mỗi người chỉ có tối đa một yêu cầu đang mở (Mới hoặc Đã liên hệ). Học viên đang học cũng gửi được. Giáo vụ MUST nhận thông báo trong hệ thống và email, xem danh sách yêu cầu (lọc theo trạng thái Mới / Đã liên hệ / Đã đóng), cập nhật trạng thái kèm ghi chú, với người và thời điểm xử lý được ghi lại.
- **FR-S22**: Học viên tiềm năng MUST tự đăng ký được một gói học đang mở bán. Hệ thống tạo ghi danh ở trạng thái "Chờ thanh toán", học phí bằng giá gói lúc đăng ký, giáo viên phụ trách là giáo viên hiện tại của học viên nếu đã có (FR-S32), ngược lại để trống, đánh dấu nguồn "Tự đăng ký", và hiển thị hướng dẫn thanh toán thủ công (nội dung lấy từ cấu hình triển khai). Giáo vụ MUST nhận thông báo. Mỗi học viên chỉ có tối đa một ghi danh tự đăng ký đang "Chờ thanh toán".
- **FR-S23**: Giáo vụ MUST phân công được giáo viên phụ trách cho học viên có ghi danh tự đăng ký chưa có giáo viên (phân công theo học viên, FR-S32). Hệ thống MUST chặn ghi nhận thanh toán cho ghi danh chưa có giáo viên phụ trách, nên ghi danh chỉ chuyển "Đang dùng" khi đã có giáo viên và thanh toán đầu tiên. Quy tắc kích hoạt, công nợ và hạn sử dụng giữ nguyên như FR-024/FR-025 của 001. Học viên MUST tự hủy được ghi danh tự đăng ký khi chưa có thanh toán nào.
- **FR-S24**: Giáo vụ MUST đánh dấu được mỗi gói học là "mở bán cho tự đăng ký" hay không. Chỉ gói đang mở bán mới hiện cho học viên tiềm năng, kèm khóa học, số buổi, thời lượng, thời hạn và giá.

**Bài kiểm tra trong dạy học**

- **FR-S25**: Giáo viên MUST giao được một bài đã xuất bản (mục đích Dạy học hoặc Cả hai) cho học viên mình phụ trách, với hạn làm tùy chọn. Chỉ bài mục đích Dạy học mới có lựa chọn cho học viên xem đáp án và giải thích sau khi chấm. Giáo vụ giao được cho bất kỳ học viên nào. Câu tự luận do người giao chấm; giáo vụ chấm được mọi bài. Nộp sau hạn vẫn được nhận nhưng đánh dấu trễ.
- **FR-S26**: Kết quả bài được giao MUST gồm điểm từng câu, điểm theo kỹ năng và tổng điểm quy về thang 0–10 (làm tròn 0,1). Giáo viên phụ trách chấm câu tự luận. Kết quả hiện trong trang tiến bộ của học viên (FR-021 của 001) và được lưu có cấu trúc (FR-028 của 001).

**Phân quyền và dữ liệu**

- **FR-S27**: Phân quyền MUST được kiểm tra ở hệ thống cho mọi thao tác. Học viên (tiềm năng hoặc đang học) chỉ thấy lượt làm, kết quả, yêu cầu và ghi danh của mình. Giáo viên chỉ thấy bài làm của học viên mình phụ trách và bài test đầu vào được giao chấm. Đáp án đúng và hướng dẫn chấm không bao giờ được gửi tới người làm khi lượt làm còn mở.
- **FR-S28**: Ẩn danh hóa theo FR-031 của 001 MUST bao gồm cả câu trả lời tự luận, nhận xét chấm, yêu cầu tư vấn, thông tin đăng ký và các từ đã đánh dấu không hiểu của học viên. Điểm số và kết quả chẩn đoán giữ ở dạng không định danh.

**Chẩn đoán điểm yếu (không dùng AI) và giáo viên phụ trách** *(Session 2026-11-25)*

- **FR-S29**: Mỗi câu hỏi MUST có nhãn chẩn đoán do người soạn gán: (a) **mức CEFR** của câu (A1–C2); (b) **loại kiến thức**: Ngữ pháp (làm được nhờ nắm cấu trúc, không cần hiểu hết nghĩa), Từ vựng, hoặc Hiểu nghĩa (phải hiểu cả câu hoặc đoạn); (c) **một hoặc nhiều chủ đề** chọn từ danh mục chủ đề chung (ví dụ: giới từ, hiện tại hoàn thành, quá khứ đơn, câu điều kiện, từ vựng du lịch). Giáo vụ MUST quản lý được danh mục chủ đề (thêm, sửa tên, ngừng dùng; không xóa chủ đề đã được gán). Nhãn bắt buộc với bài Test đầu vào/Cả hai khi xuất bản (FR-S12), tùy chọn với bài Dạy học.
- **FR-S30**: Người làm MUST đánh dấu được các từ mình không hiểu trong nội dung câu hỏi, lựa chọn và đoạn đọc, **cả trong lúc làm bài và sau khi xem kết quả**; bỏ đánh dấu được. Việc đánh dấu không ảnh hưởng điểm và không làm lộ đáp án. Hệ thống MUST xác định mức CEFR của từ theo danh sách từ vựng phân mức (nguồn miễn phí được phép dùng thương mại, có ghi nguồn); từ không có trong danh sách được tính là "trên B2" hoặc theo mức người soạn gán cho câu.
- **FR-S31**: Kết quả bài test đầu vào MUST có phần chẩn đoán gồm: (a) tỷ lệ đúng theo loại kiến thức (Ngữ pháp / Từ vựng / Hiểu nghĩa); (b) danh sách **chủ đề yếu**: chủ đề có tỷ lệ sai từ ngưỡng (mặc định 50%, tối thiểu 2 câu) trở lên, sắp theo tỷ lệ sai, kèm số câu sai / tổng; (c) **mức từ vựng ước lượng**: mức cao nhất mà người làm không đánh dấu từ 90% trở lên số từ đã gặp ở mức đó (mặc định, đổi qua cấu hình), đối chiếu với tỷ lệ đúng câu Từ vựng; (d) danh sách từ đã đánh dấu, nhóm theo mức. Phần chẩn đoán MUST hiện cho người làm, giáo viên phụ trách và giáo vụ, được lưu có cấu trúc (FR-028 của 001) để dùng sinh lộ trình ở feature sau, và không chứa đáp án đúng.
- **FR-S32**: Mỗi học viên MUST có tối đa **một giáo viên phụ trách** tại một thời điểm, dùng chung cho mọi ghi danh chưa hủy của học viên đó. Ghi danh mới (giáo vụ tạo hoặc tự đăng ký) tự nhận giáo viên hiện tại của học viên; giáo vụ không chọn được giáo viên khác cho riêng một ghi danh. Đổi giáo viên là đổi cho học viên, áp dụng cho mọi ghi danh chưa hủy, giữ lịch sử và quy tắc hủy buổi đã đặt của FR-006 (001).

### Key Entities *(include if feature involves data)*

- **Tài khoản người dùng (mở rộng)**: thêm nguồn tạo (Giáo vụ tạo / Tự đăng ký), trạng thái xác thực email, trạng thái "Học viên tiềm năng".
- **Token xác thực email**: dùng một lần, hết hạn 24 giờ, gắn với tài khoản.
- **Bài kiểm tra (Test)**: tên, mô tả, mục đích, thời gian làm bài, bảng ngưỡng CEFR, trạng thái, người tạo, phạm vi (thư viện chung / riêng của giáo viên); có nhiều phiên bản.
- **Phiên bản bài kiểm tra (Test version)**: bản cố định của nội dung bài lúc xuất bản; lượt làm gắn với phiên bản.
- **Nhóm câu (Question group)**: đoạn nghe (tệp âm thanh, số lần nghe tối đa) hoặc đoạn đọc chung cho nhiều câu con.
- **Câu hỏi (Question)**: loại, nội dung, các lựa chọn và đáp án đúng, kỹ năng, điểm, giải thích, hướng dẫn chấm, giới hạn số từ, mức CEFR, loại kiến thức, các chủ đề.
- **Chủ đề (Topic)**: tên, trạng thái (đang dùng / ngừng); danh mục chung do giáo vụ quản lý, gán cho câu hỏi.
- **Từ vựng phân mức (Leveled word)**: từ, mức CEFR, nguồn danh sách.
- **Từ đánh dấu không hiểu (Unknown word)**: lượt làm, câu hỏi, từ, mức CEFR, thời điểm đánh dấu (lúc làm / sau kết quả).
- **Kết quả chẩn đoán**: tỷ lệ đúng theo loại kiến thức, chủ đề yếu, mức từ vựng ước lượng.
- **Tệp âm thanh (Audio asset)**: tệp gắn với nhóm câu nghe, lưu qua dịch vụ lưu trữ tệp.
- **Cài đặt test đầu vào công khai**: bài và phiên bản đang dùng, thời hạn làm lại.
- **Lần giao bài (Test assignment)**: bài, học viên, người giao, hạn làm, có cho xem đáp án hay không.
- **Lượt làm bài (Attempt)**: người làm, phiên bản bài, nguồn (test đầu vào / lần giao), thời điểm bắt đầu, hạn kết thúc, thời điểm nộp, cờ trễ, trạng thái (Đang làm / Đã nộp / Đang chờ chấm / Hoàn tất).
- **Câu trả lời (Answer)**: lựa chọn hoặc văn bản, điểm, nhận xét chấm, người chấm, thời điểm chấm.
- **Kết quả theo kỹ năng**: điểm đạt/tối đa, mức CEFR (test đầu vào) hoặc thang 0–10 (dạy học).
- **Yêu cầu tư vấn (Consultation request)**: học viên, số điện thoại, khung giờ, ghi chú, trạng thái, người xử lý, ghi chú xử lý.
- **Gói học (mở rộng)**: cờ "mở bán cho tự đăng ký".
- **Ghi danh (mở rộng)**: nguồn (Giáo vụ / Tự đăng ký); giáo viên phụ trách có thể trống khi đang "Chờ thanh toán" và học viên chưa có giáo viên; mọi ghi danh chưa hủy của một học viên cùng một giáo viên (FR-S32).

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-S01**: Người mới hoàn tất đăng ký và xác thực email trong dưới 3 phút (không tính thời gian chờ email đến).
- **SC-S02**: Email xác thực đến hộp thư trong dưới 2 phút với ít nhất 95% lượt đăng ký.
- **SC-S03**: Giáo vụ lần đầu dùng công cụ soạn được một bài 20 câu (có ít nhất một nhóm câu nghe) trong dưới 30 phút mà không cần hướng dẫn riêng.
- **SC-S04**: Kết quả phần trắc nghiệm hiển thị ngay khi nộp (người làm không phải chờ), và đúng 100% khi đối chiếu tay với đáp án.
- **SC-S05**: 0 trường hợp người làm thấy được đáp án đúng của bài test đầu vào hoặc bài làm của người khác.
- **SC-S06**: 0 trường hợp mất câu trả lời đã nhập khi tải lại trang hoặc mất kết nối ngắn trong lúc làm bài.
- **SC-S07**: Sau 3 tháng, ít nhất 30% học viên tiềm năng đã làm test gửi yêu cầu tư vấn hoặc đăng ký gói (đo sau ra mắt).
- **SC-S08**: 100% yêu cầu tư vấn và ghi danh tự đăng ký hiển thị cho giáo vụ kèm thông báo trong vòng 1 phút sau khi gửi.
- **SC-S09**: Với bài test đầu vào đã gán nhãn, 100% kết quả có phần chẩn đoán (loại kiến thức, chủ đề yếu, mức từ vựng) đúng khi đối chiếu tay với bảng tính trên cùng bài làm.
- **SC-S10**: 0 học viên có hai ghi danh chưa hủy với hai giáo viên phụ trách khác nhau.

## Assumptions

- Học viên tiềm năng là một trạng thái của tài khoản học viên, không phải vai trò mới; phân quyền vẫn theo 3 vai trò của 001.
- Kỹ năng Nói không có loại câu ghi âm trong feature này (ghi âm trực tiếp vẫn là [GĐ2] như 001); bài chỉ đánh giá Nói nếu người soạn tự gắn kỹ năng Nói cho câu tự luận. Mặc định kết quả Nói là "Chưa đánh giá".
- Chấm tự động bằng AI cho câu tự luận ngoài phạm vi; câu tự luận luôn chấm tay. Chẩn đoán điểm yếu (FR-S29–S31) dùng luật, không gọi dịch vụ AI.
- Danh sách từ vựng phân mức mặc định là CEFR-J (phủ A1–B2, dùng miễn phí kể cả thương mại khi ghi nguồn; cần xác nhận lại điều khoản ở nguồn chính thức trước khi đưa lên bản thật).
- Không có thanh toán trực tuyến; ghi danh tự đăng ký đi theo luồng ghi nhận thanh toán thủ công của 001.
- Không có CAPTCHA trả phí; chống lạm dụng bằng giới hạn tần suất và bắt buộc xác thực email (chi phí 0 đồng).
- Email xác thực dùng lại kênh gửi email hiện có (cùng cơ chế với đặt lại mật khẩu và lời mời).
- Ngưỡng CEFR mặc định ở FR-S17 là điểm khởi đầu hợp lý; trung tâm hiệu chỉnh sau khi có dữ liệu thực tế.
- Thời hạn làm lại test 30 ngày và hạn link xác thực 24 giờ là mặc định, đổi được qua cấu hình triển khai, không có màn hình cấu hình.
- Bài tập dạng văn bản hiện có (FR-020 của 001) giữ nguyên; bài kiểm tra được giao là chức năng bổ sung, không thay thế.
- Đăng nhập bằng mạng xã hội (Google, Facebook) ngoài phạm vi.
