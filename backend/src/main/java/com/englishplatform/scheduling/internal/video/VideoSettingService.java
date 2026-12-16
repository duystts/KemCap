package com.englishplatform.scheduling.internal.video;

import com.englishplatform.shared.web.BusinessException;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cài đặt nhà cung cấp phòng học video ở runtime (Admin bật/tắt trên giao diện). Nếu chưa ghi đè
 * trong DB thì dùng giá trị mặc định từ biến môi trường {@code app.providers.video}.
 */
@Service
public class VideoSettingService {

  private final VideoProviderSettingRepository repository;
  private final LiveKitVideoRoomProvider liveKit;
  private final VideoProviderMode envDefault;

  VideoSettingService(
      VideoProviderSettingRepository repository,
      LiveKitVideoRoomProvider liveKit,
      @Value("${app.providers.video:livekit}") String envProvider) {
    this.repository = repository;
    this.liveKit = liveKit;
    this.envDefault = VideoProviderMode.fromConfig(envProvider);
  }

  public record View(
      VideoProviderMode provider,
      boolean configuredInDb,
      VideoProviderMode envDefault,
      boolean livekitConfigured) {}

  @Transactional(readOnly = true)
  public View get() {
    VideoProviderMode dbValue = repository.findSingleton().getProvider();
    VideoProviderMode effective = dbValue != null ? dbValue : envDefault;
    return new View(effective, dbValue != null, envDefault, liveKit.isConfigured());
  }

  @Transactional(readOnly = true)
  public VideoProviderMode effectiveProvider() {
    VideoProviderMode dbValue = repository.findSingleton().getProvider();
    return dbValue != null ? dbValue : envDefault;
  }

  /** {@code provider == null} đưa về dùng mặc định của biến môi trường. */
  @Transactional
  public View update(VideoProviderMode provider, UUID adminId) {
    if (provider == VideoProviderMode.LIVEKIT && !liveKit.isConfigured()) {
      throw BusinessException.validation(
          "provider",
          "Chưa cấu hình LIVEKIT_URL / LIVEKIT_API_KEY / LIVEKIT_API_SECRET trên máy chủ");
    }
    if (provider == VideoProviderMode.FAKE && envDefault != VideoProviderMode.FAKE) {
      throw BusinessException.validation(
          "provider", "Chế độ giả lập chỉ khả dụng ở môi trường phát triển/kiểm thử");
    }
    VideoProviderSetting setting = repository.findSingletonForUpdate();
    setting.change(provider, adminId);
    return get();
  }
}
