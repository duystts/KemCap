# User Stories & Personas — Sinh bản nháp lộ trình học theo luật từ kết quả test đầu vào (003-rule-based-learning-path)

**Nguồn**: spec.md của feature 003 (User Scenarios US1–US3, Edge Cases, FR-P01..FR-P18, Key Entities, Assumptions A-1..A-8), `checklists/requirements.md` và `.specify/memory/constitution.md` (v1.1.0). Đối chiếu thêm FR-017/FR-018 của 001 và FR-S30/FR-S31/FR-S32 của 002. File này BỔ SUNG chứ không thay thế spec.md; nếu có mâu thuẫn, spec.md và constitution được ưu tiên.

**Ngày viết**: 2026-11-30

**Quy ước**:
- ID story: `S-US<x>.<n>` theo User Story của spec 003; story xuyên suốt dùng `S-X.<n>`.
- Ưu tiên kế thừa spec: US1, US2 là P1; US3 là P2. Story xuyên suốt lấy P1.
- Phân quyền MUST kiểm ở backend (constitution V). "Không thấy" nghĩa là API cũng từ chối, không chỉ ẩn giao diện.
- *(xem M-x)*: acceptance phụ thuộc một điểm ở mục "Mâu thuẫn / lỗ hổng spec".
- Phạm vi tối thiểu (hạn 2026-12-10): không thêm story ngoài FR của spec; mẫu lộ trình của giáo vụ (GĐ2 FR-017) ngoài phạm vi.

---

## Personas

### P1 — Giáo viên phụ trách
- **Mục tiêu**: có sẵn một lộ trình hợp lý cho học viên mới ngay sau test đầu vào; chỉnh nhanh theo kinh nghiệm rồi duyệt; biết rõ mỗi mục sinh từ dữ liệu chẩn đoán nào.
- **Nỗi đau hiện tại**: phải đọc kết quả chẩn đoán rồi tự gõ lộ trình từ đầu (FR-017 của 001); dễ bỏ sót chủ đề yếu hoặc từ học viên đánh dấu.
- **Tần suất dùng / thiết bị**: mỗi khi nhận học viên mới hoặc học viên làm lại test; máy tính.
- **Quyền truy cập dữ liệu** (constitution V, FR-P10, FR-S32 của 002):
  - Đọc/ghi: bản nháp của học viên mình **đang** phụ trách (xem, sửa, duyệt, bỏ, sinh lại); lộ trình đang dùng của học viên đó theo FR-018.
  - Đọc: tóm tắt chẩn đoán của lượt test nguồn (không có đáp án đúng).
  - Không được: xem hay thao tác bản nháp của học viên không phụ trách, kể cả bản nháp của học viên mình từng phụ trách trước khi đổi giáo viên.

### P2 — Giáo vụ
- **Mục tiêu**: nắm học viên nào đã có bản nháp chờ duyệt; duyệt thay khi học viên chưa có giáo viên hoặc giáo viên vắng (A-4); sinh lại cho kết quả test cũ (A-8).
- **Nỗi đau hiện tại**: không biết học viên tiềm năng nào đã làm test xong để phân công giáo viên và chuẩn bị lộ trình.
- **Tần suất dùng / thiết bị**: hằng ngày; máy tính.
- **Quyền truy cập dữ liệu** (FR-P10, FR-P17):
  - Đọc/ghi: bản nháp của mọi học viên (xem, sửa, duyệt, bỏ, sinh lại).
  - Đọc: tóm tắt chẩn đoán, nhãn chờ duyệt trên hồ sơ học viên.
  - Không được: đổi luật sinh trên giao diện (giới hạn và ngưỡng chỉ đổi qua cấu hình triển khai, FR-P08).

### P3 — Học viên
- **Mục tiêu**: sau test đầu vào có lộ trình riêng, rõ mình cần học gì trước.
- **Nỗi đau hiện tại**: làm test xong chỉ thấy kết quả, không biết bước tiếp theo.
- **Tần suất dùng / thiết bị**: xem lộ trình vài lần mỗi tháng; điện thoại hoặc máy tính.
- **Quyền truy cập dữ liệu** (FR-P10, FR-P14):
  - Đọc: lộ trình đang dùng và lộ trình đã lưu trữ của chính mình (sau khi được duyệt).
  - Không được: thấy bản nháp hoặc dấu hiệu có bản nháp; không nhận thông báo tạo bản nháp.

### Tác nhân hệ thống (không phải persona)
- **Hệ thống (tác vụ tự động)**: nhận sự kiện "kết quả test đầu vào chấm xong" từ 002, sinh bản nháp theo luật cố định (không AI, không dịch vụ ngoài), thay bản nháp cũ, gửi thông báo trong hệ thống. Dùng làm chủ ngữ trong một số acceptance.

---

## Story map

| Epic / User story spec | Story con (INVEST) | Persona | Ưu tiên | Unit (điền sau) |
|---|---|---|---|---|
| US1 Tự sinh bản nháp | S-US1.1 Kích hoạt sinh khi kết quả chấm xong | Hệ thống | P1 | |
| | S-US1.2 Mức mục tiêu và chặng "Khắc phục chủ đề yếu" | Hệ thống | P1 | |
| | S-US1.3 Chặng "Từ vựng mức M" | Hệ thống | P1 | |
| | S-US1.4 Chặng "Nâng kỹ năng" và chặng dự phòng | Hệ thống | P1 | |
| | S-US1.5 Sinh tất định, luật đổi qua cấu hình | Hệ thống | P1 | |
| | S-US1.6 Thông báo giáo viên và giáo vụ | P1, P2 | P1 | |
| US2 Xem, sửa, duyệt | S-US2.1 Xem bản nháp kèm tóm tắt chẩn đoán | P1, P2 | P1 | |
| | S-US2.2 Sửa bản nháp không cần lý do, chống sửa chồng | P1, P2 | P1 | |
| | S-US2.3 Duyệt khi học viên chưa có lộ trình | P1, P2, P3 | P1 | |
| | S-US2.4 Duyệt thay lộ trình đang dùng (có lý do) | P1, P2 | P1 | |
| | S-US2.5 Nhãn "Có lộ trình chờ duyệt" | P1, P2 | P1 | |
| US3 Bỏ và sinh lại | S-US3.1 Bỏ bản nháp | P1, P2 | P2 | |
| | S-US3.2 Sinh lại thủ công | P1, P2 | P2 | |
| | S-US3.3 Thay bản nháp khi có kết quả test mới | Hệ thống, P1 | P2 | |
| Xuyên suốt | S-X.1 Phân quyền bản nháp theo giáo viên phụ trách hiện tại | P1, P2, P3 | P1 | |

---

## Stories chi tiết

### S-US1.1 — Kích hoạt sinh bản nháp khi kết quả test đầu vào chấm xong
**As a** hệ thống **I want** sinh bản nháp ngay khi một lượt test đầu vào chấm xong toàn bộ **so that** giáo viên có lộ trình gợi ý mà không phải bấm gì.

**Acceptance (Given/When/Then)**:
1. Given lượt test đầu vào (mục đích Test đầu vào hoặc Cả hai, qua luồng test đầu vào của 002) mọi câu chấm tự động, When học viên nộp, Then bản nháp được tạo, gắn học viên, lượt test nguồn và ngày làm test.
2. Given lượt còn câu tự luận chưa chấm, When học viên nộp, Then chưa có bản nháp; When người chấm chấm xong câu cuối, Then bản nháp được tạo.
3. Given bài Dạy học được giao (kể cả bài mục đích Cả hai nhưng giao qua luồng Dạy học), When chấm xong, Then không sinh bản nháp.
4. Given lượt test đầu vào chấm xong trước khi feature chạy (A-8), When feature được triển khai, Then không tự sinh bản nháp.
5. Given học viên chưa có giáo viên phụ trách, When kết quả chấm xong, Then bản nháp vẫn được tạo.

**Truy vết**: FR-P01, FR-P02, US1 (kịch bản 1, 2), Edge "chưa có giáo viên", "không phải test đầu vào", A-8

### S-US1.2 — Mức mục tiêu và chặng "Khắc phục chủ đề yếu"
**As a** hệ thống **I want** đặt tên lộ trình theo mức hiện tại → mục tiêu và đưa chủ đề yếu thành chặng đầu **so that** lỗ hổng kiến thức được ưu tiên xử lý.

**Acceptance (Given/When/Then)**:
1. Given mức tổng A2, When sinh, Then tên bản nháp là "Lộ trình A2 → B1".
2. Given mức tổng Dưới A1, When sinh, Then mục tiêu là A1; Given mức tổng C2, Then mục tiêu là C2.
3. Given chủ đề yếu "Hiện tại hoàn thành" (sai 3/4) và "Giới từ" (sai 2/3), When sinh, Then chặng 1 "Khắc phục chủ đề yếu" có 2 mục theo thứ tự trong kết quả, mục tiêu dạng "Sai 3/4 câu ở test đầu vào; ôn và luyện đến khi làm đúng ổn định".
4. Given 13 chủ đề yếu, When sinh, Then chỉ lấy 10 chủ đề đầu.
5. Given chủ đề yếu đã ngừng dùng trong danh mục, When sinh, Then dùng tên đã lưu trong kết quả.
6. Given không có chủ đề yếu, When sinh, Then không có chặng 1.

**Truy vết**: FR-P03, FR-P04, US1 (kịch bản 3), Edge "Dưới A1", "C2", "không có chủ đề yếu", "chủ đề ngừng dùng", "quá nhiều chủ đề"

### S-US1.3 — Chặng "Từ vựng mức M"
**As a** hệ thống **I want** gom các từ học viên đánh dấu theo mức thành chặng từ vựng **so that** giáo viên có sẵn danh sách từ cần dạy.

**Acceptance (Given/When/Then)**:
1. Given mức từ vựng A2 và từ đánh dấu ở A1, A2, B1, When sinh, Then chặng "Từ vựng mức B1" có mục "Từ vựng A1", "Từ vựng A2", "Từ vựng B1", mỗi mục liệt kê từ đánh dấu ở mức đó theo thứ tự chữ cái.
2. Given một mức có 45 từ đánh dấu, When sinh, Then mục đó chỉ có 30 từ đầu theo chữ cái.
3. Given không mức nào từ A1 đến M có từ đánh dấu, When sinh, Then chặng có một mục "Mở rộng từ vựng mức <M>".
4. Given mức từ vựng Dưới A1, Then M = A1. *(xem M-3 cho trường hợp mức B2 trở lên)*
5. Given kết quả không có mức từ vựng, When sinh, Then không có chặng 2.

**Truy vết**: FR-P05, Edge "không có mức từ vựng", "quá nhiều từ đánh dấu"

### S-US1.4 — Chặng "Nâng kỹ năng" và chặng dự phòng
**As a** hệ thống **I want** liệt kê kỹ năng dưới mức mục tiêu và loại kiến thức yếu **so that** lộ trình bao phủ cả kỹ năng chứ không chỉ chủ đề.

**Acceptance (Given/When/Then)**:
1. Given mục tiêu B1, Nghe A1, Đọc A2, Viết B1, When sinh, Then chặng "Nâng kỹ năng lên B1" có "Nghe: A1 → B1" rồi "Đọc: A2 → B1"; không có mục Viết.
2. Given kỹ năng Nói "Chưa đánh giá", When sinh, Then có mục "Đánh giá kỹ năng Nói trong buổi học đầu".
3. Given tỷ lệ đúng Ngữ pháp 40%, When sinh, Then cuối chặng có mục "Củng cố Ngữ pháp".
4. Given mục tiêu C2 (mức tổng C2), When sinh, Then chặng đổi tên "Duy trì và củng cố mức C2".
5. Given mọi chặng rỗng, When sinh, Then có đúng một chặng "Lên mức <mục tiêu>" với một mục "Mục tiêu học tập (giáo viên điền)".
6. Given bất kỳ bản nháp nào, Then thứ tự chặng 1 → 2 → 3, mốc thời gian trống, mọi chặng và mục "Chưa bắt đầu".

**Truy vết**: FR-P06, FR-P07, Edge "C2", "mọi chặng rỗng", "Chưa đánh giá"

### S-US1.5 — Sinh tất định, luật đổi qua cấu hình
**As a** giáo vụ **I want** cùng kết quả luôn ra cùng bản nháp và các ngưỡng chỉnh được khi triển khai **so that** kết quả kiểm chứng được và không phụ thuộc AI.

**Acceptance (Given/When/Then)**:
1. Given cùng một kết quả chẩn đoán, When sinh hai lần, Then hai bản nháp giống hệt (tên chặng, thứ tự, nội dung mục). *(xem M-1)*
2. Given cấu hình đổi giới hạn chủ đề thành 5, When sinh với 8 chủ đề yếu, Then chặng 1 có 5 mục.
3. Given việc sinh chạy, Then không gọi dịch vụ AI hay dịch vụ bên ngoài nào.
4. Given bộ ít nhất 8 kết quả mẫu (gồm các edge case), When sinh, Then khớp 100% bản nháp mong đợi viết tay (SC-P02).

**Truy vết**: FR-P08, US1 (kịch bản 4), SC-P02

### S-US1.6 — Thông báo giáo viên và giáo vụ khi có bản nháp
**As a** giáo viên phụ trách **I want** nhận thông báo kèm link khi bản nháp được tạo hoặc thay **so that** tôi duyệt kịp trước buổi học đầu.

**Acceptance (Given/When/Then)**:
1. Given học viên có giáo viên phụ trách, When bản nháp được tạo, Then giáo viên đó và giáo vụ nhận thông báo trong hệ thống có link mở bản nháp.
2. Given học viên chưa có giáo viên, When bản nháp được tạo, Then chỉ giáo vụ nhận thông báo.
3. Given bất kỳ trường hợp nào, Then học viên không nhận thông báo này (giáo viên và giáo vụ nhận cả trong hệ thống lẫn email theo OQ-7, thay A-6).

**Truy vết**: FR-P09, US1 (kịch bản 1), OQ-7

### S-US2.1 — Xem bản nháp kèm tóm tắt chẩn đoán
**As a** giáo viên phụ trách **I want** thấy cây chặng → mục cạnh tóm tắt chẩn đoán **so that** tôi đối chiếu được vì sao mỗi mục xuất hiện.

**Acceptance (Given/When/Then)**:
1. Given một bản nháp, When giáo viên phụ trách mở, Then thấy cây chặng → mục trong trình sửa lộ trình của 001, và tóm tắt: mức từng kỹ năng, mức tổng, chủ đề yếu (sai/tổng), mức từ vựng, ngày làm test.
2. Given tóm tắt hiển thị, Then không có đáp án đúng.
3. Given một mục bất kỳ, Then giáo viên chỉ ra được dữ liệu chẩn đoán đã sinh ra nó (SC-P05).

**Truy vết**: FR-P11, US2 (kịch bản 1), SC-P05

### S-US2.2 — Sửa bản nháp không cần lý do, chống sửa chồng
**As a** giáo viên phụ trách **I want** sửa tự do (thêm, bớt, đổi tên, sắp xếp, đặt mốc) mà không ghi lý do **so that** chỉnh nhanh trước khi duyệt.

**Acceptance (Given/When/Then)**:
1. Given bản nháp đang mở, When giáo viên sửa và lưu, Then thay đổi được giữ, không hỏi lý do, không ghi lịch sử điều chỉnh.
2. Given giáo viên và giáo vụ cùng mở bản nháp, When người sau lưu trên phiên bản cũ, Then bị từ chối và được báo tải lại.
3. Given bản nháp bị hệ thống thay (S-US3.3) trong lúc giáo viên đang sửa, When giáo viên lưu, Then bị từ chối như sửa chồng. *(xem M-4)*

**Truy vết**: FR-P12, US2 (kịch bản 2, 5)

### S-US2.3 — Duyệt khi học viên chưa có lộ trình
**As a** giáo viên phụ trách **I want** bấm Duyệt để bản nháp thành lộ trình đang dùng **so that** học viên thấy lộ trình ngay.

**Acceptance (Given/When/Then)**:
1. Given học viên chưa có lộ trình đang dùng, When giáo viên duyệt, Then bản nháp thành lộ trình đang dùng, ghi người duyệt, thời điểm, nguồn "Lập từ kết quả test đầu vào ngày <ngày>", và lịch sử lộ trình có dòng đầu tiên là dòng duyệt.
2. Given đã duyệt, Then học viên nhận thông báo "Lộ trình học của bạn đã sẵn sàng" và thấy lộ trình đúng nội dung đã sửa trên trang lộ trình.
3. Given bản nháp không còn chặng nào, When bấm Duyệt, Then bị từ chối.
4. Given lộ trình đã duyệt, When giáo viên sửa tiếp, Then áp dụng FR-018 (bắt buộc lý do, có lịch sử).

**Truy vết**: FR-P13, FR-P14, US2 (kịch bản 3)

### S-US2.4 — Duyệt thay lộ trình đang dùng
**As a** giáo viên phụ trách **I want** duyệt bản nháp mới khi học viên đã có lộ trình, kèm lý do **so that** lộ trình cũ vẫn xem lại được.

**Acceptance (Given/When/Then)**:
1. Given học viên đã có lộ trình đang dùng, When giáo viên bấm Duyệt, Then hệ thống yêu cầu lý do; thiếu lý do thì không duyệt được.
2. Given đã nhập lý do, When duyệt, Then lộ trình cũ chuyển "Đã lưu trữ" (vẫn xem được trong lịch sử), bản nháp thành lộ trình đang dùng, lý do ghi vào lịch sử của lộ trình mới. *(xem M-2)*

**Truy vết**: FR-P13, US2 (kịch bản 4), A-5

### S-US2.5 — Nhãn "Có lộ trình chờ duyệt"
**As a** giáo viên phụ trách **I want** thấy học viên nào có bản nháp chờ duyệt **so that** không bỏ sót.

**Acceptance (Given/When/Then)**:
1. Given học viên có bản nháp, When giáo viên hoặc giáo vụ mở hồ sơ học viên, Then thấy báo có bản nháp chờ duyệt kèm link.
2. Given danh sách học viên của giáo viên, Then học viên có bản nháp mang nhãn "Có lộ trình chờ duyệt"; nhãn mất sau khi duyệt hoặc bỏ.
3. Given học viên xem hồ sơ của mình, Then không thấy nhãn hay báo nào.

**Truy vết**: FR-P17, FR-P10

### S-US3.1 — Bỏ bản nháp
**As a** giáo viên phụ trách **I want** bỏ bản nháp không phù hợp **so that** học viên không bị ảnh hưởng.

**Acceptance (Given/When/Then)**:
1. Given một bản nháp, When giáo viên bấm Bỏ, Then hệ thống hỏi xác nhận; hủy xác nhận thì bản nháp giữ nguyên.
2. Given đã xác nhận, Then bản nháp bị xóa, lộ trình đang dùng (nếu có) không đổi.

**Truy vết**: FR-P15, US3 (kịch bản 1)

### S-US3.2 — Sinh lại thủ công
**As a** giáo viên phụ trách hoặc giáo vụ **I want** sinh bản nháp từ kết quả test đầu vào gần nhất **so that** xử lý được bản nháp đã bỏ hoặc kết quả có trước feature.

**Acceptance (Given/When/Then)**:
1. Given học viên có kết quả test đầu vào chấm xong và không có bản nháp, When bấm "Sinh bản nháp từ test đầu vào", Then bản nháp mới được tạo từ kết quả gần nhất. *(xem M-5)*
2. Given đang có bản nháp, When bấm sinh lại, Then hệ thống cảnh báo chỉnh sửa sẽ mất; chỉ thay khi xác nhận.
3. Given học viên chưa có kết quả test đầu vào chấm xong, Then nút bị vô hiệu kèm giải thích.
4. Given vừa bỏ bản nháp, When sinh lại từ cùng kết quả, Then bản nháp mới giống bản sinh lần đầu. *(xem M-1)*

**Truy vết**: FR-P16, FR-P02, US3 (kịch bản 2, 4), A-8

### S-US3.3 — Thay bản nháp khi có kết quả test mới
**As a** hệ thống **I want** thay bản nháp chưa duyệt khi học viên có kết quả test đầu vào mới **so that** mỗi học viên chỉ có một bản nháp dựa trên dữ liệu mới nhất.

**Acceptance (Given/When/Then)**:
1. Given học viên có bản nháp chưa duyệt (kể cả đã sửa), When kết quả test đầu vào mới chấm xong, Then bản nháp cũ bị thay bằng bản mới, không hỏi xác nhận.
2. Given bản nháp vừa bị thay, Then giáo viên phụ trách và giáo vụ nhận thông báo nói rõ bản nháp đã được thay.
3. Given lượt nguồn bị hủy hoặc bài bị gỡ sau khi có bản nháp, Then bản nháp giữ nguyên.

**Truy vết**: FR-P02, FR-P09, US3 (kịch bản 3), Edge "lượt bị hủy hoặc bài bị gỡ"

### S-X.1 — Phân quyền bản nháp theo giáo viên phụ trách hiện tại
**As a** giáo vụ **I want** chỉ giáo viên phụ trách hiện tại và giáo vụ thao tác được bản nháp **so that** dữ liệu học viên được bảo vệ (constitution V).

**Acceptance (Given/When/Then)**:
1. Given học viên đăng nhập, When mở trang lộ trình hoặc mở thẳng đường dẫn bản nháp, Then không thấy bản nháp hay dấu hiệu của nó; lộ trình đang dùng (nếu có) vẫn hiện như trước.
2. Given giáo viên không phụ trách, When mở, sửa, duyệt, bỏ hoặc sinh lại bản nháp (kể cả gọi trực tiếp), Then bị từ chối.
3. Given giáo vụ phân công giáo viên cho học viên đang có bản nháp, Then giáo viên đó thấy bản nháp ngay.
4. Given đổi giáo viên phụ trách, Then giáo viên mới tiếp quản bản nháp, giáo viên cũ mất quyền xem.
5. Given ma trận phân quyền (học viên, GV phụ trách, GV khác, giáo vụ × xem/sửa/duyệt/bỏ/sinh lại), Then 100% ô cho kết quả đúng (SC-P04).

**Truy vết**: FR-P10, US1 (kịch bản 5), US2 (kịch bản 6), Edge "chưa có giáo viên", "đổi giáo viên", SC-P04

---

## Gaps (FR / SC chưa có story riêng)

- **FR-P18** (lưu có cấu trúc, xóa/ẩn danh cùng dữ liệu học tập): yêu cầu dữ liệu, không có hành vi người dùng mới; xử lý ở plan (schema + hook ẩn danh hóa sẵn có) và kiểm bằng test tích hợp. Edge "học viên bị ẩn danh hóa" đi theo FR này.
- **SC-P01** (bản nháp có trong 1 phút) và **SC-P03** (duyệt trong dưới 10 phút): chỉ tiêu phi chức năng, kiểm ở bước test/demo, không tách story.
- Mọi FR-P01..FR-P17 khác đều có ít nhất một story.

## Mâu thuẫn / lỗ hổng spec (kèm khuyến nghị)

- **M-1 — "Cùng kết quả chẩn đoán" không cố định**: FR-S30 của 002 cho học viên đánh dấu/bỏ đánh dấu từ **cả sau khi xem kết quả**, nên mức từ vựng và từ đánh dấu của cùng một lượt có thể đổi. Khi đó sinh lại (US3 Independent Test "giống bản sinh lần đầu") sẽ khác, và bản nháp đã sinh lệch với tóm tắt chẩn đoán. *Khuyến nghị*: luật sinh đọc trạng thái chẩn đoán **tại thời điểm sinh**; FR-P08 hiểu là "cùng dữ liệu chẩn đoán tại thời điểm sinh". Đánh dấu thêm sau đó không tự sinh lại; giáo viên bấm sinh lại nếu cần. Tóm tắt trên màn bản nháp nên hiện dữ liệu đã dùng để sinh (snapshot).
- **M-2 — 001 không có trạng thái "Đã lưu trữ"**: Key Entities ghi "Đang dùng / Đã lưu trữ như cũ", nhưng FR-017/FR-018 của 001 không nêu trạng thái này (chỉ có lịch sử điều chỉnh). *Khuyến nghị*: coi việc thêm trạng thái lưu trữ (và "một lộ trình đang dùng mỗi học viên") là mở rộng thuộc phạm vi 003; kiểm code 001 ở bước reverse-engineering/plan trước khi chốt migration.
- **M-3 — Mức từ vựng B2 trở lên chưa rõ**: FR-P05 nói "trên B2 → trên B2" nhưng không nói mức B2 thì M là "trên B2" hay C1, và mục "Từ vựng trên B2" có được tạo không (FR-S30: từ không có trong danh sách tính "trên B2"). *Khuyến nghị*: thang từ vựng là A1 < A2 < B1 < B2 < "trên B2"; B2 → M = "trên B2"; mục cho "trên B2" được tạo nếu có từ đánh dấu.
- **M-4 — Thay bản nháp tự động khi giáo viên đang sửa**: US3 kịch bản 3 thay bản nháp đã sửa không hỏi xác nhận, trong khi FR-P16 (sinh lại thủ công) bắt cảnh báo. Spec không nói lần lưu của giáo viên lên bản nháp đã bị thay xử lý ra sao. *Khuyến nghị*: giữ hành vi tự thay theo spec (A-1), coi lần lưu đó là xung đột phiên bản (từ chối, báo tải lại), và nội dung thông báo thay nêu rõ chỉnh sửa trước đó đã mất.
- **M-5 — "Kết quả chấm xong gần nhất" khi lượt bị hủy**: Edge nói lượt bị hủy thì bản nháp giữ nguyên, nhưng FR-P16 không nói sinh lại có bỏ qua lượt đã hủy không. *Khuyến nghị*: sinh lại chỉ lấy lượt test đầu vào chấm xong, chưa hủy, gần nhất theo thời điểm nộp.
- **M-6 — Giáo vụ duyệt so với FR-017 của 001**: A-4 cho giáo vụ duyệt, nhưng FR-017/FR-018 của 001 chỉ nói giáo viên tạo/điều chỉnh lộ trình. Sau khi giáo vụ duyệt, ai sửa lộ trình theo FR-018 chưa rõ. *Khuyến nghị*: giữ A-4; việc sửa lộ trình đang dùng vẫn theo quyền của 001 (giáo viên phụ trách), không mở rộng thêm.
- **M-7 — Thông báo khi phân công/đổi giáo viên**: Edge nói giáo viên mới thấy bản nháp ngay, nhưng FR-P09 chỉ thông báo lúc tạo/thay. Giáo viên mới có thể không biết có bản nháp. *Khuyến nghị*: không thêm thông báo (phạm vi tối thiểu); nhãn "Có lộ trình chờ duyệt" (FR-P17) đủ để phát hiện.
