-- U11 (R-23, FR-012 của 001): link phòng họp ngoài (Google Meet, Zoom…) của giáo viên.
-- Null = chưa cài; ứng dụng chỉ nhận https:// (NFR-SEC-15).
ALTER TABLE teacher_profile ADD COLUMN meeting_url VARCHAR(500);
