package com.englishplatform.learning;

/**
 * API công khai để các module khác (như {@code ai}) tra mức độ từ vựng CEFR-J của một từ mà không
 * chạm vào package {@code internal} của {@code learning}.
 */
public interface VocabApi {

  String levelOf(String word);
}
