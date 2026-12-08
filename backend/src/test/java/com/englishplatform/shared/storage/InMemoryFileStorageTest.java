package com.englishplatform.shared.storage;

/** Adapter giả cho test (constitution II: mỗi port có adapter fake). */
class InMemoryFileStorageTest extends FileStorageContractTest {

  private final InMemoryFileStorage storage = new InMemoryFileStorage();

  @Override
  protected FileStorage storage() {
    return storage;
  }
}
