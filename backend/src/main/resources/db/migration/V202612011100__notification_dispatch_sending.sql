-- T149 (U5 R5): bản ghi được nhận (SENDING) và commit trước khi gửi email; next_attempt_at là hạn giữ chỗ
ALTER TABLE notification_dispatch DROP CONSTRAINT notification_dispatch_status_check;
ALTER TABLE notification_dispatch
  ADD CONSTRAINT notification_dispatch_status_check
    CHECK (status IN ('PENDING', 'SENDING', 'SENT', 'FAILED'));
