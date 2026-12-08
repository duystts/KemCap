package com.englishplatform.learning.internal.test.web;

import com.englishplatform.learning.internal.test.authoring.AudioAsset;
import com.englishplatform.learning.internal.test.authoring.AudioAssetService;
import com.englishplatform.shared.security.CurrentUser;
import java.util.UUID;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Tải lên và phát âm thanh bài kiểm tra (FR-S13, NFR-SEC-08/09, NFR-PERF-03, R-19). Phát bằng xác
 * thực Bearer như mọi endpoint (FE fetch blob); trả {@code Resource} để Spring xử lý {@code Range}
 * → 206.
 */
@RestController
@RequestMapping("/api/v1/test-media")
class TestMediaController {

  private final AudioAssetService service;

  TestMediaController(AudioAssetService service) {
    this.service = service;
  }

  record UploadResponse(UUID assetId, String contentType, long sizeBytes) {}

  /** {@code required = false}: thiếu tệp thì service trả 400 sau khi đã kiểm quyền (matrix). */
  @PostMapping
  @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
  ResponseEntity<UploadResponse> upload(
      @RequestParam(name = "file", required = false) MultipartFile file) {
    AudioAsset asset = service.upload(file, CurrentUser.require().id());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(new UploadResponse(asset.getId(), asset.getContentType(), asset.getSizeBytes()));
  }

  @GetMapping("/{assetId}")
  @PreAuthorize("isAuthenticated()")
  ResponseEntity<Resource> play(@PathVariable UUID assetId) {
    AudioAssetService.Media media = service.open(assetId, CurrentUser.require());
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(media.asset().getContentType()))
        .header("X-Content-Type-Options", "nosniff")
        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().build().toString())
        .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
        .header(HttpHeaders.ACCEPT_RANGES, "bytes")
        .body(media.resource());
  }
}
