package com.englishplatform.notification.internal;

import com.englishplatform.notification.EmailSender;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Adapter giả: lưu email trong bộ nhớ để test đọc lại; {@link #failNext} giả lập SMTP lỗi. */
@Component
@ConditionalOnProperty(name = "app.providers.email", havingValue = "fake")
public class FakeEmailSender implements EmailSender {

  private final List<EmailMessage> sent = new CopyOnWriteArrayList<>();
  private final AtomicInteger failuresLeft = new AtomicInteger();
  private final AtomicReference<Consumer<EmailMessage>> onSend = new AtomicReference<>(m -> {});

  @Override
  public void send(EmailMessage message) {
    onSend.get().accept(message);
    if (failuresLeft.getAndUpdate(n -> Math.max(0, n - 1)) > 0) {
      throw new IllegalStateException("SMTP giả lập lỗi");
    }
    sent.add(message);
  }

  /** {@code times} lần gửi tiếp theo sẽ ném lỗi. */
  public void failNext(int times) {
    failuresLeft.set(times);
  }

  /** Móc chạy đúng lúc gửi (trước khi có kết quả), để test quan sát trạng thái DB khi đó. */
  public void onSend(Consumer<EmailMessage> hook) {
    onSend.set(hook);
  }

  public List<EmailMessage> sent() {
    return List.copyOf(sent);
  }

  public void clear() {
    sent.clear();
    failuresLeft.set(0);
    onSend.set(m -> {});
  }
}
