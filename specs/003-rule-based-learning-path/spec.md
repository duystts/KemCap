# Feature Specification: Sinh bản nháp lộ trình học theo luật từ kết quả test đầu vào

**Feature Branch**: `feat/003-rule-based-learning-path`

**Created**: 2026-11-30

**Status**: Draft

**Input**: User description: "Feature 003 — Sinh bản nháp lộ trình học theo luật từ kết quả chẩn đoán test đầu vào, giáo viên duyệt. Bối cảnh: góp ý giảng viên 2026-11-25 (học viên tự đăng ký → làm test → hệ thống đánh giá và lên lộ trình riêng), người dùng chốt KHÔNG dùng AI, đánh giá theo luật. Đầu vào: kết quả chẩn đoán của feature 002 (trình độ CEFR từng kỹ năng theo ngưỡng ≥70%, danh sách chủ đề yếu (sai ≥50%, ≥2 câu) theo nhãn chủ đề/loại kiến thức, mức từ vựng (không đánh dấu ≥90% số từ), từ không hiểu học viên đánh dấu). Hệ thống sinh bản nháp lộ trình (mục tiêu/chặng theo mức CEFR, ưu tiên chủ đề yếu, danh sách từ vựng cần học theo mức) dựa trên module lộ trình học có sẵn của 001. Giáo viên chính của học viên (quy tắc 1 HV 1 GV) xem, sửa, duyệt hoặc bỏ bản nháp; chỉ bản đã duyệt mới hiện cho học viên. Hạn báo cáo cuối 2026-12-10 nên phạm vi tối thiểu, tái dùng tối đa code 001/002."

## Bối cảnh và phạm vi

- Giảng viên góp ý (2026-11-25): học viên tự đăng ký → làm test → hệ thống **đánh giá và lên lộ trình riêng**. Người dùng chốt không dùng AI; mọi bước dùng **luật cố định**, cùng đầu vào luôn cho cùng bản nháp.
- Feature 002 đã có phần chẩn đoán có cấu trúc (FR-S17, FR-S29–S31 của 002): mức CEFR từng kỹ năng và mức tổng, tỷ lệ đúng theo loại kiến thức, chủ đề yếu, mức từ vựng ước lượng, từ đã đánh dấu theo mức.
- Feature 001 đã có lộ trình cá nhân (FR-017, FR-018 của 001): chặng → chủ đề, sửa kèm lý do, lịch sử điều chỉnh. Feature này **không** tạo khái niệm lộ trình mới. Bản nháp có cùng cấu trúc chặng → chủ đề và khi duyệt thì trở thành lộ trình đang dùng.
- Giáo viên phụ trách là giáo viên duy nhất của học viên theo FR-S32 của 002.
- Hạn báo cáo cuối 2026-12-10 nên chỉ làm phần tối thiểu ở dưới. Mẫu lộ trình do giáo vụ soạn (GĐ2 của FR-017) vẫn để sau.

## Clarifications

### Session 2026-11-30 (bước stories, Claude chốt theo khuyến nghị, chờ người dùng review)

- M-1: Học viên còn đánh dấu từ sau khi xem kết quả (FR-S30 của 002) → bản nháp sinh theo dữ liệu chẩn đoán **tại thời điểm sinh** và lưu lại bản chụp đó để đối chiếu (FR-P11). Đánh dấu thêm từ hoặc chấm lại sau đó **không** tự sinh lại; giáo viên dùng nút sinh lại (FR-P16). "Tất định" ở FR-P08 nghĩa là cùng bản chụp chẩn đoán → cùng bản nháp.
- M-2: Lộ trình đã có trạng thái Đang dùng / Đã lưu trữ trong hệ thống hiện tại; dùng lại.
- M-3: Thang mức từ vựng: A1 < A2 < B1 < B2 < "trên B2". Mức ước lượng B2 → M = "trên B2"; mức ước lượng "trên B2" → M = "trên B2" (không cao hơn).
- M-4: Lần lưu hoặc duyệt của giáo viên lên bản nháp đã bị thay (do có kết quả mới) bị từ chối như xung đột phiên bản; giáo viên tải lại để thấy bản nháp mới.
- M-5: Sinh lại chỉ lấy lượt test đầu vào chưa hủy, đã chấm xong, nộp gần nhất.
- M-6: Giáo vụ được sửa/duyệt lộ trình như quyền ghi lộ trình hiện có của giáo vụ (A-4).
- M-7: Giáo viên mới được phân công không nhận thông báo riêng; nhận biết qua nhãn "Có lộ trình chờ duyệt" (FR-P17).

### Session 2026-11-30 (bước reverse, Claude chốt, chờ người dùng review)

- OQ-3: "Kỹ năng" ở FR-P06 gồm cả Ngữ pháp/Từ vựng (kỹ năng thứ 5 của câu hỏi, FR-S09 của 002).
- OQ-4: Tên chủ đề yếu được chụp lại lúc sinh (bản nháp lưu chữ), đổi tên danh mục sau đó không ảnh hưởng bản nháp.
- OQ-6: Lần duyệt khi học viên chưa có lộ trình không bắt lý do; lịch sử ghi "Duyệt lộ trình lập từ test đầu vào ngày <ngày>".
- OQ-7 (sửa A-6): dùng cơ chế thông báo sẵn có của hệ thống (trong hệ thống **và** email), không làm kênh "chỉ trong hệ thống" mới. Số email nhỏ (một lần sinh, một lần duyệt), vẫn trong hạn mức gói email miễn phí.
- OQ-8: Học viên hoặc giáo viên không phụ trách mở thẳng bản nháp nhận "Không tìm thấy" (không lộ việc bản nháp tồn tại).
- OQ-9: Kết quả của lượt nộp **sớm hơn** lượt đã sinh bản nháp hiện tại (chấm xong muộn) không thay bản nháp; chỉ lượt nộp muộn hơn hoặc bằng mới thay.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Hệ thống tự sinh bản nháp lộ trình khi có kết quả test đầu vào (Priority: P1)

Học viên làm xong bài test đầu vào. Khi kết quả đã chấm xong hết (gồm câu tự luận), hệ thống tự sinh một **bản nháp lộ trình** cho học viên theo luật: chặng khắc phục chủ đề yếu, chặng từ vựng theo mức, chặng nâng kỹ năng lên mức kế tiếp. Giáo viên phụ trách (nếu có) và giáo vụ được thông báo.

**Why this priority**: đây chính là điều giảng viên yêu cầu ("hệ thống lên lộ trình riêng"). Không có bước này thì feature không có giá trị.

**Independent Test**: dùng một lượt test đầu vào đã chấm xong, có 2 chủ đề yếu, mức tổng A2, mức từ vựng A2 và 12 từ đánh dấu. Kiểm tra bản nháp được tạo đúng các chặng và mục theo luật ở FR-P03–FR-P06, và học viên không xem được bản nháp.

**Acceptance Scenarios**:

1. **Given** một lượt test đầu vào vừa nộp, mọi câu chấm tự động, **When** kết quả được ghi, **Then** hệ thống tạo bản nháp lộ trình gắn với học viên và với lượt test đó, và báo cho giáo viên phụ trách và giáo vụ.
2. **Given** một lượt test đầu vào còn câu tự luận chưa chấm, **When** học viên nộp bài, **Then** chưa có bản nháp. **When** người chấm chấm xong câu cuối, **Then** bản nháp được tạo.
3. **Given** kết quả có mức tổng A2, chủ đề yếu "Hiện tại hoàn thành" (sai 3/4) và "Giới từ" (sai 2/3), **When** sinh bản nháp, **Then** chặng đầu là "Khắc phục chủ đề yếu" với 2 mục theo đúng thứ tự tỷ lệ sai, mỗi mục ghi số câu sai / tổng.
4. **Given** cùng một kết quả chẩn đoán, **When** sinh bản nháp hai lần, **Then** hai bản nháp giống hệt nhau (tên chặng, thứ tự, nội dung mục).
5. **Given** học viên đăng nhập, **When** mở trang lộ trình của mình, **Then** không thấy bản nháp hay bất kỳ dấu hiệu nào của nó; nếu đã có lộ trình đang dùng thì vẫn thấy lộ trình đó như trước.

---

### User Story 2 - Giáo viên xem, sửa và duyệt bản nháp (Priority: P1)

Giáo viên phụ trách mở bản nháp, thấy bên cạnh là tóm tắt chẩn đoán đã dùng để sinh nó. Giáo viên sửa tự do (thêm, bớt, đổi tên, sắp xếp chặng và mục, đặt mốc thời gian) rồi bấm **Duyệt**. Bản nháp trở thành lộ trình đang dùng của học viên, học viên được thông báo và thấy lộ trình.

**Why this priority**: lộ trình tự sinh chỉ là gợi ý. Giáo viên phải kiểm và chịu trách nhiệm trước khi học viên thấy, đúng như yêu cầu "giáo viên duyệt".

**Independent Test**: với một bản nháp sẵn có, giáo viên phụ trách sửa một mục, đặt mốc cho một chặng, duyệt. Kiểm tra học viên thấy lộ trình đúng nội dung đã sửa, có ghi nguồn "Lập từ kết quả test đầu vào ngày …", và lịch sử lộ trình có dòng duyệt.

**Acceptance Scenarios**:

1. **Given** một bản nháp, **When** giáo viên phụ trách mở nó, **Then** thấy cây chặng → mục và tóm tắt chẩn đoán (mức từng kỹ năng, mức tổng, chủ đề yếu, mức từ vựng, ngày làm test).
2. **Given** giáo viên đang sửa bản nháp, **When** lưu, **Then** thay đổi được giữ và không cần ghi lý do (bản nháp chưa có lịch sử điều chỉnh).
3. **Given** học viên chưa có lộ trình đang dùng, **When** giáo viên duyệt, **Then** bản nháp trở thành lộ trình đang dùng và học viên nhận thông báo trong hệ thống.
4. **Given** học viên đã có lộ trình đang dùng, **When** giáo viên duyệt bản nháp, **Then** hệ thống yêu cầu lý do, chuyển lộ trình cũ sang "Đã lưu trữ" (vẫn xem lại được), đưa bản nháp thành lộ trình đang dùng và ghi lý do vào lịch sử.
5. **Given** hai người (giáo viên và giáo vụ) cùng mở một bản nháp, **When** người sau lưu hoặc duyệt dựa trên phiên bản cũ, **Then** bị từ chối và được báo tải lại.
6. **Given** giáo viên không phụ trách học viên, **When** cố mở hoặc duyệt bản nháp, **Then** bị từ chối.

---

### User Story 3 - Bỏ bản nháp và sinh lại (Priority: P2)

Giáo viên thấy bản nháp không phù hợp thì bấm **Bỏ**, bản nháp mất và học viên không bị ảnh hưởng. Giáo viên hoặc giáo vụ có thể **sinh lại** bản nháp từ kết quả test đầu vào gần nhất của học viên. Học viên làm lại test đầu vào thì bản nháp mới thay bản nháp chưa duyệt.

**Why this priority**: cần để xử lý các trường hợp thường gặp, nhưng luồng chính (US1, US2) vẫn dùng được khi chưa có phần này.

**Independent Test**: bỏ một bản nháp, kiểm học viên vẫn giữ lộ trình cũ (nếu có); bấm sinh lại, kiểm bản nháp mới giống bản sinh lần đầu.

**Acceptance Scenarios**:

1. **Given** một bản nháp, **When** giáo viên bấm Bỏ và xác nhận, **Then** bản nháp bị xóa, lộ trình đang dùng (nếu có) giữ nguyên.
2. **Given** học viên có ít nhất một kết quả test đầu vào đã chấm xong và không có bản nháp, **When** giáo viên bấm "Sinh bản nháp từ test đầu vào", **Then** bản nháp mới được tạo từ kết quả gần nhất.
3. **Given** học viên đang có bản nháp chưa duyệt (kể cả đã sửa), **When** có kết quả test đầu vào mới chấm xong, **Then** bản nháp cũ được thay bằng bản nháp mới và giáo viên được thông báo là bản nháp đã được thay.
4. **Given** đang có bản nháp, **When** giáo viên bấm sinh lại, **Then** hệ thống cảnh báo các chỉnh sửa trên bản nháp hiện tại sẽ mất và chỉ thay khi giáo viên xác nhận.

### Edge Cases

- **Học viên chưa có giáo viên phụ trách** (học viên tiềm năng mới làm test): bản nháp vẫn được tạo, giáo vụ được báo. Khi giáo vụ phân công giáo viên, giáo viên đó thấy bản nháp ngay (quyền theo giáo viên phụ trách hiện tại).
- **Đổi giáo viên phụ trách** khi đang có bản nháp: giáo viên mới tiếp quản bản nháp, giáo viên cũ mất quyền xem.
- **Kết quả không có chủ đề yếu**: bỏ chặng "Khắc phục chủ đề yếu".
- **Bài không hiển thị từ nào có mức** (không có mức từ vựng): bỏ chặng từ vựng.
- **Mức tổng Dưới A1**: mức mục tiêu là A1.
- **Mức tổng C2**: mức mục tiêu giữ C2, chặng kỹ năng đổi tên thành "Duy trì và củng cố mức C2".
- **Mọi chặng đều rỗng** (mọi kỹ năng đã ở mức mục tiêu, không có chủ đề yếu, không có dữ liệu từ vựng): vẫn tạo một chặng "Lên mức <mục tiêu>" có một mục chung để giáo viên điền tiếp.
- **Kỹ năng "Chưa đánh giá"** (bài test không có câu kỹ năng đó, ví dụ Nói): thêm mục "Đánh giá kỹ năng <tên> trong buổi học đầu" thay cho mục nâng mức.
- **Chủ đề yếu đã ngừng dùng** trong danh mục: vẫn dùng tên đã lưu trong kết quả.
- **Quá nhiều chủ đề yếu hoặc từ đánh dấu**: chỉ lấy theo giới hạn ở FR-P04, FR-P05; phần còn lại không đưa vào bản nháp nhưng vẫn nằm trong kết quả test.
- **Bài test không phải test đầu vào** (bài Dạy học được giao): không sinh bản nháp.
- **Lượt làm bị hủy hoặc bài bị gỡ** sau khi đã có bản nháp: bản nháp giữ nguyên, giáo viên tự quyết.
- **Học viên bị ẩn danh hóa** (xóa dữ liệu cá nhân): bản nháp bị xóa cùng dữ liệu học tập theo cơ chế sẵn có.

## Requirements *(mandatory)*

### Functional Requirements

**Sinh bản nháp**

- **FR-P01**: Hệ thống MUST tự sinh bản nháp lộ trình cho học viên khi một lượt làm **bài test đầu vào** (mục đích Test đầu vào hoặc Cả hai, làm qua luồng test đầu vào của 002) có kết quả **chấm xong toàn bộ**: ngay khi nộp nếu mọi câu chấm tự động, hoặc khi câu tự luận cuối cùng được chấm. Bài Dạy học được giao không sinh bản nháp.
- **FR-P02**: Mỗi học viên MUST có tối đa **một** bản nháp tại một thời điểm. Bản nháp mới (từ kết quả mới hoặc sinh lại) thay bản nháp chưa duyệt. Bản nháp MUST ghi lại lượt test nguồn và ngày làm test.
- **FR-P03**: **Mức hiện tại** = mức tổng của kết quả; **mức mục tiêu** = mức CEFR kế tiếp (Dưới A1 → A1; C2 → C2). Tên bản nháp: "Lộ trình <mức hiện tại> → <mức mục tiêu>".
- **FR-P04**: Chặng 1 **"Khắc phục chủ đề yếu"**: mỗi chủ đề yếu (FR-S31b của 002) là một mục, theo đúng thứ tự trong kết quả, tối đa **10** mục. Tên mục = tên chủ đề. Mục tiêu của mục ghi "Sai <x>/<y> câu ở test đầu vào; ôn và luyện đến khi làm đúng ổn định". Không có chủ đề yếu thì bỏ chặng.
- **FR-P05**: Chặng 2 **"Từ vựng mức <M>"**, trong đó M là mức từ vựng kế tiếp sau mức từ vựng ước lượng (Dưới A1 → A1; trên B2 → "trên B2"). Mỗi mức từ A1 đến M có ít nhất một từ được đánh dấu thì thành một mục "Từ vựng <mức>", với mục tiêu liệt kê các từ đã đánh dấu ở mức đó (tối đa **30** từ mỗi mục, theo thứ tự chữ cái). Nếu không mức nào có từ đánh dấu thì chặng có một mục "Mở rộng từ vựng mức <M>". Kết quả không có mức từ vựng thì bỏ chặng.
- **FR-P06**: Chặng 3 **"Nâng kỹ năng lên <mức mục tiêu>"**: mỗi kỹ năng có mức thấp hơn mức mục tiêu là một mục "<Kỹ năng>: <mức hiện tại của kỹ năng> → <mức mục tiêu>", xếp từ kỹ năng có mức thấp nhất. Kỹ năng "Chưa đánh giá" có mục "Đánh giá kỹ năng <tên> trong buổi học đầu". Nếu loại kiến thức Ngữ pháp, Từ vựng hoặc Hiểu nghĩa có tỷ lệ đúng dưới 50% thì thêm mục "Củng cố <loại kiến thức>" ở cuối chặng.
- **FR-P07**: Thứ tự chặng cố định: 1 → 2 → 3, bỏ chặng rỗng. Mọi chặng đều rỗng thì tạo một chặng "Lên mức <mức mục tiêu>" có một mục "Mục tiêu học tập (giáo viên điền)". Mốc thời gian để trống. Mọi chặng và mục ở trạng thái "Chưa bắt đầu".
- **FR-P08**: Việc sinh MUST là **tất định**: cùng kết quả chẩn đoán luôn cho cùng bản nháp. Không gọi dịch vụ AI hay dịch vụ bên ngoài. Các giới hạn (10 chủ đề, 30 từ) và ngưỡng 50% của FR-P06 MUST đổi được qua cấu hình triển khai.
- **FR-P09**: Khi bản nháp được tạo hoặc thay, hệ thống MUST gửi thông báo (theo cơ chế thông báo sẵn có) cho giáo viên phụ trách (nếu có) và giáo vụ, kèm link mở bản nháp. Học viên không nhận thông báo này.

**Xem, sửa, duyệt, bỏ**

- **FR-P10**: Chỉ **giáo viên phụ trách hiện tại** của học viên và **giáo vụ** MUST xem, sửa, duyệt, bỏ và sinh lại được bản nháp. Học viên và giáo viên khác MUST NOT thấy bản nháp, kể cả khi mở thẳng đường dẫn (nhận "Không tìm thấy").
- **FR-P11**: Màn bản nháp MUST hiện cây chặng → mục dùng chung trình sửa lộ trình của 001, kèm tóm tắt chẩn đoán của lượt test nguồn: mức từng kỹ năng, mức tổng, chủ đề yếu (sai/tổng), mức từ vựng, ngày làm. Phần tóm tắt không chứa đáp án đúng.
- **FR-P12**: Sửa bản nháp MUST NOT yêu cầu lý do và MUST NOT ghi lịch sử điều chỉnh. Hai người cùng sửa thì người lưu sau trên phiên bản cũ bị từ chối (như FR-018 của 001).
- **FR-P13**: **Duyệt** MUST biến bản nháp thành lộ trình đang dùng của học viên, ghi người duyệt, thời điểm duyệt và nguồn ("Lập từ kết quả test đầu vào ngày <ngày>"), và tạo dòng đầu tiên trong lịch sử lộ trình. Nếu học viên đã có lộ trình đang dùng thì duyệt MUST yêu cầu lý do; lộ trình cũ chuyển "Đã lưu trữ" và vẫn xem được trong lịch sử; lý do được ghi vào lịch sử của lộ trình mới. Bản nháp rỗng (không có chặng nào) MUST NOT duyệt được.
- **FR-P14**: Sau khi duyệt, học viên MUST nhận thông báo "Lộ trình học của bạn đã sẵn sàng" và thấy lộ trình trên trang lộ trình như mọi lộ trình của 001. Từ đó việc sửa theo FR-018 (bắt buộc lý do, có lịch sử).
- **FR-P15**: **Bỏ** MUST xóa bản nháp sau khi người dùng xác nhận; lộ trình đang dùng (nếu có) không đổi.
- **FR-P16**: **Sinh lại** MUST lấy kết quả test đầu vào chấm xong gần nhất của học viên. Nếu đang có bản nháp thì MUST cảnh báo chỉnh sửa sẽ mất và chỉ thay khi người dùng xác nhận. Học viên chưa có kết quả test đầu vào chấm xong thì nút này bị vô hiệu kèm giải thích.
- **FR-P17**: Trang hồ sơ học viên (phía giáo viên và giáo vụ) MUST cho biết học viên có bản nháp chờ duyệt. Danh sách học viên của giáo viên MUST có nhãn "Có lộ trình chờ duyệt".

**Dữ liệu**

- **FR-P18**: Bản nháp, lượt test nguồn và thông tin duyệt MUST được lưu có cấu trúc (FR-028 của 001) và bị xóa hoặc ẩn danh cùng dữ liệu học tập của học viên theo cơ chế sẵn có.

### Key Entities

- **Bản nháp lộ trình**: thuộc một học viên (tối đa một); có tên, cây chặng → mục cùng cấu trúc với lộ trình của 001, lượt test nguồn, ngày làm test, thời điểm sinh, phiên bản (chống sửa chồng). Không có lịch sử điều chỉnh.
- **Lộ trình học (mở rộng 001)**: thêm nguồn (Giáo viên soạn / Từ test đầu vào), lượt test nguồn, người duyệt và thời điểm duyệt. Trạng thái Đang dùng / Đã lưu trữ như cũ.
- **Kết quả chẩn đoán (của 002, chỉ đọc)**: mức từng kỹ năng, mức tổng, tỷ lệ theo loại kiến thức, chủ đề yếu (sai/tổng), mức từ vựng, từ đánh dấu theo mức.
- **Cấu hình luật sinh**: số chủ đề yếu tối đa (10), số từ tối đa mỗi mục (30), ngưỡng củng cố loại kiến thức (50%).

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-P01**: 100% lượt test đầu vào chấm xong có bản nháp lộ trình cho giáo viên hoặc giáo vụ xem trong vòng 1 phút.
- **SC-P02**: Với bộ kết quả mẫu dùng để kiểm thử (ít nhất 8 trường hợp, gồm các edge case ở trên), bản nháp sinh ra khớp 100% với bản nháp mong đợi viết tay theo luật FR-P03–FR-P07.
- **SC-P03**: Giáo viên xem, chỉnh và duyệt một bản nháp điển hình (3 chặng, 10–15 mục) trong dưới 10 phút.
- **SC-P04**: Không có trường hợp nào học viên hoặc giáo viên không phụ trách xem được bản nháp (kiểm bằng ma trận phân quyền).
- **SC-P05**: Mỗi mục trong bản nháp chỉ ra được dữ liệu chẩn đoán đã sinh ra nó (chủ đề yếu, từ đánh dấu, mức kỹ năng hoặc loại kiến thức), giáo viên tự đối chiếu được trên màn hình.

## Assumptions

Các điểm dưới đây Claude tự chọn mặc định (người dùng yêu cầu làm ngay, hạn 10/12). Người dùng review lại sau.

- **A-1** Sinh **tự động** khi kết quả chấm xong, thay vì giáo viên bấm mới sinh, vì giảng viên yêu cầu "hệ thống lên lộ trình". Nút sinh lại vẫn có.
- **A-2** Mức mục tiêu chỉ là **một mức kế tiếp**, không đọc mục tiêu học (IELTS/TOEIC…) của học viên. Giáo viên tự chỉnh nếu học viên có mục tiêu xa hơn.
- **A-3** Bản nháp **không đặt mốc thời gian**, vì chưa có dữ liệu về số buổi/tuần đủ tin cậy để tính. Giáo viên đặt khi duyệt.
- **A-4** Giáo vụ cũng duyệt được (dự phòng khi học viên chưa có giáo viên hoặc giáo viên vắng).
- **A-5** Duyệt khi đã có lộ trình đang dùng thì **thay thế** lộ trình cũ (lưu trữ), không gộp.
- **A-6** ~~Chỉ thông báo trong hệ thống~~ → dùng thông báo sẵn có (trong hệ thống + email), xem OQ-7.
- **A-7** Không có thư viện tài liệu/bài học gắn theo chủ đề; mục trong bản nháp chỉ là tên và mục tiêu dạng chữ. Mẫu lộ trình do giáo vụ soạn vẫn là GĐ2.
- **A-8** Kết quả test đầu vào làm trước khi feature này chạy không tự sinh bản nháp; giáo viên dùng nút sinh lại.
- Phụ thuộc: feature 002 (kết quả chẩn đoán, FR-S32 một giáo viên phụ trách), feature 001 (lộ trình, trình sửa lộ trình, thông báo trong hệ thống, ẩn danh hóa).
