package com.englishplatform.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.support.ApiTestSupport;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/**
 * {@code POST /auth/forgot-password} bị giới hạn: 1 lần / 60 giây và 3 lần / giờ cho mỗi email, đếm
 * trước khi tra DB nên email không tồn tại cũng bị đếm (002 NFR-SEC-05, R-05).
 */
class ForgotPasswordRateLimitIT extends ApiTestSupport {

  private ResultActions forgot(String email) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/forgot-password")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"" + email + "\"}"));
  }

  @Test
  void secondRequestWithin60SecondsIsRateLimited() throws Exception {
    String email = uniqueEmail(); // không tồn tại trong DB
    forgot(email).andExpect(status().isAccepted());

    MvcResult limited =
        forgot(email)
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
            .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
            .andReturn();
    int retryAfter = Integer.parseInt(limited.getResponse().getHeader(HttpHeaders.RETRY_AFTER));
    assertThat(retryAfter).isBetween(1, 60);

    clock.advance(Duration.ofSeconds(61));
    forgot(email).andExpect(status().isAccepted());
  }

  @Test
  void fourthRequestWithinOneHourIsRateLimited() throws Exception {
    String email = uniqueEmail();
    for (int i = 0; i < 3; i++) {
      forgot(email).andExpect(status().isAccepted());
      clock.advance(Duration.ofSeconds(61));
    }

    forgot(email)
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
        .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
    forgot(uniqueEmail()).andExpect(status().isAccepted());
  }

  @Test
  void emailIsNormalizedBeforeCounting() throws Exception {
    String email = uniqueEmail();
    forgot(email).andExpect(status().isAccepted());

    forgot("  " + email.toUpperCase() + " ").andExpect(status().isTooManyRequests());
  }
}
