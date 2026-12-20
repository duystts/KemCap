package com.englishplatform.learning.internal.test.vocab;

import com.englishplatform.learning.VocabApi;
import org.springframework.stereotype.Component;

@Component
class VocabApiImpl implements VocabApi {

  private final VocabService vocabService;

  VocabApiImpl(VocabService vocabService) {
    this.vocabService = vocabService;
  }

  @Override
  public String levelOf(String word) {
    return vocabService.levelOf(word).name();
  }
}
