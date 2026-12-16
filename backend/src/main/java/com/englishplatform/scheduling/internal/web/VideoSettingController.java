package com.englishplatform.scheduling.internal.web;

import com.englishplatform.scheduling.internal.video.VideoProviderMode;
import com.englishplatform.scheduling.internal.video.VideoSettingService;
import com.englishplatform.shared.security.CurrentUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Cài đặt nhà cung cấp phòng học video (LiveKit / Link ngoài), chỉ giáo vụ (ADMIN). */
@RestController
@RequestMapping("/api/v1/scheduling/video-setting")
@PreAuthorize("hasRole('ADMIN')")
class VideoSettingController {

  private final VideoSettingService service;

  VideoSettingController(VideoSettingService service) {
    this.service = service;
  }

  record UpdateRequest(VideoProviderMode provider) {}

  @GetMapping
  VideoSettingService.View get() {
    return service.get();
  }

  @PutMapping
  VideoSettingService.View update(@RequestBody(required = false) UpdateRequest request) {
    VideoProviderMode mode = request == null ? null : request.provider();
    return service.update(mode, CurrentUser.require().id());
  }
}
