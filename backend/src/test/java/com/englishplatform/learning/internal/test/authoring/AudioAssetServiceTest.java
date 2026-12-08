package com.englishplatform.learning.internal.test.authoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.englishplatform.shared.storage.InMemoryFileStorage;
import java.io.ByteArrayInputStream;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Review U3 F5: lưu bản ghi lỗi hoặc giao dịch rollback thì không để lại tệp mồ côi. */
class AudioAssetServiceTest {

  private final InMemoryFileStorage storage = new InMemoryFileStorage();
  private final AudioAssetRepository repo = mock(AudioAssetRepository.class);
  private final AudioAssetService service =
      new AudioAssetService(repo, storage, mock(MediaAccessPolicy.class));

  @AfterEach
  void clearSync() {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  private void store() {
    service.store(
        new ByteArrayInputStream(new byte[] {1, 2, 3}),
        3,
        "audio/mpeg",
        "a.mp3",
        UUID.randomUUID());
  }

  @Test
  void failedInsertDeletesStoredFile() {
    when(repo.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("lỗi"));
    assertThatThrownBy(this::store).isInstanceOf(DataIntegrityViolationException.class);
    assertThat(storage.size()).isZero();
  }

  @Test
  void rollbackAfterSaveDeletesStoredFile() {
    when(repo.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    TransactionSynchronizationManager.initSynchronization();
    store();
    assertThat(storage.size()).isEqualTo(1);

    for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
      s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
    }
    assertThat(storage.size()).isZero();
  }

  @Test
  void commitKeepsStoredFile() {
    when(repo.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    TransactionSynchronizationManager.initSynchronization();
    store();
    for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
      s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
    }
    assertThat(storage.size()).isEqualTo(1);
  }
}
