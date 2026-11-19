package com.englishplatform.learning.internal.test.scoring;

import java.math.BigDecimal;

/**
 * Bảng ngưỡng CEFR: cận dưới (%) của A2, B1, B2, C1, C2; dưới {@code a2} là A1 (R-14, S-US2.13).
 * Hợp lệ khi tăng ngặt và nằm trong 0–100.
 */
public record CefrBands(int a2, int b1, int b2, int c1, int c2) {

  public static final CefrBands DEFAULT = new CefrBands(20, 40, 60, 75, 90);

  public static CefrBands of(int[] bands) {
    if (bands == null || bands.length != 5) {
      throw new IllegalArgumentException("Bảng ngưỡng CEFR phải có đúng 5 giá trị");
    }
    return new CefrBands(bands[0], bands[1], bands[2], bands[3], bands[4]);
  }

  /** Đủ 5 phần tử, tăng ngặt, trong 0–100. */
  public static boolean isValid(int[] bands) {
    return bands != null && bands.length == 5 && of(bands).isAscending();
  }

  public boolean isAscending() {
    int[] v = toArray();
    if (v[0] < 0 || v[4] > 100) {
      return false;
    }
    for (int i = 1; i < v.length; i++) {
      if (v[i] <= v[i - 1]) {
        return false;
      }
    }
    return true;
  }

  public int[] toArray() {
    return new int[] {a2, b1, b2, c1, c2};
  }

  /** Mức của một phần trăm đã làm tròn 2 chữ số. */
  public CefrLevel levelOf(BigDecimal percent) {
    if (percent.compareTo(BigDecimal.valueOf(c2)) >= 0) {
      return CefrLevel.C2;
    }
    if (percent.compareTo(BigDecimal.valueOf(c1)) >= 0) {
      return CefrLevel.C1;
    }
    if (percent.compareTo(BigDecimal.valueOf(b2)) >= 0) {
      return CefrLevel.B2;
    }
    if (percent.compareTo(BigDecimal.valueOf(b1)) >= 0) {
      return CefrLevel.B1;
    }
    if (percent.compareTo(BigDecimal.valueOf(a2)) >= 0) {
      return CefrLevel.A2;
    }
    return CefrLevel.A1;
  }
}
