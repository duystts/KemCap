package com.englishplatform.learning.internal.test.authoring;

/** Loại câu (FR-S09): trắc nghiệm một đáp án, nhiều đáp án, tự luận. */
public enum QuestionType {
  SINGLE_CHOICE,
  MULTI_CHOICE,
  ESSAY;

  public boolean isChoice() {
    return this != ESSAY;
  }

  /** Số lựa chọn tối đa: 6 với một đáp án, 8 với nhiều đáp án, 0 với tự luận. */
  public int maxOptions() {
    return switch (this) {
      case SINGLE_CHOICE -> 6;
      case MULTI_CHOICE -> 8;
      case ESSAY -> 0;
    };
  }
}
