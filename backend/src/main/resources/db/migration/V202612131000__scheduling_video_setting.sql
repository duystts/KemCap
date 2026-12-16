-- Cài đặt nhà cung cấp phòng học video ở tầng ứng dụng (Admin bật/tắt trên UI).
-- provider NULL = dùng giá trị mặc định từ biến môi trường app.providers.video.
CREATE TABLE video_provider_setting (
    id          UUID PRIMARY KEY,
    singleton   BOOLEAN NOT NULL DEFAULT TRUE UNIQUE CHECK (singleton),
    provider    VARCHAR(30) CHECK (provider IS NULL OR provider IN ('LIVEKIT', 'EXTERNAL_LINK', 'FAKE')),
    updated_by  UUID,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    version     BIGINT NOT NULL DEFAULT 0
);

INSERT INTO video_provider_setting (id, singleton, provider)
VALUES ('00000000-0000-0000-0000-000000000002', TRUE, NULL);
