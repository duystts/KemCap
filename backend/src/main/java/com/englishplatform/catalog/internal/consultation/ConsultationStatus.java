package com.englishplatform.catalog.internal.consultation;

/** Mới / Đã liên hệ / Đã đóng; "đang mở" = {@code NEW} hoặc {@code CONTACTED} (spec M-12). */
public enum ConsultationStatus {
  NEW,
  CONTACTED,
  CLOSED;

  boolean canMoveTo(ConsultationStatus next) {
    return switch (this) {
      case NEW -> next == CONTACTED || next == CLOSED;
      case CONTACTED -> next == CLOSED;
      case CLOSED -> false;
    };
  }
}
