package com.englishplatform.identity;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.support.ApiTestSupport;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Chạy sau Caddy (002 NFR-SEC-13, T238): với {@code server.forward-headers-strategy=framework},
 * rate limit đăng ký đếm theo IP trong {@code X-Forwarded-For} (Caddy ghi đè header này bằng IP
 * thật của client), không theo IP của proxy. Hai client khác IP sau cùng một proxy không dùng chung
 * bộ đếm.
 */
@TestPropertySource(properties = "server.forward-headers-strategy=framework")
class ForwardedHeadersRateLimitIT extends ApiTestSupport {

  /** Mọi request đến từ cùng một proxy (Caddy trong mạng Docker). */
  private static final String PROXY_IP = "172.18.0.5";

  private String body(String email) {
    return "{\"fullName\":\"Người Mới\",\"email\":\""
        + email
        + "\",\"dateOfBirth\":\""
        + LocalDate.of(2000, 1, 1)
        + "\",\"password\":\""
        + PASSWORD
        + "\",\"acceptedPolicyVersion\":\""
        + privacy.policyVersion()
        + "\",\"timezone\":\"Asia/Ho_Chi_Minh\"}";
  }

  private ResultActions registerVia(String clientIp) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/register")
            .with(
                request -> {
                  request.setRemoteAddr(PROXY_IP);
                  return request;
                })
            .header("X-Forwarded-For", clientIp)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body(uniqueEmail())));
  }

  @Test
  void twoClientIpsBehindSameProxyDoNotShareTheRegisterCounter() throws Exception {
    String clientA = "203.0.113.10";
    String clientB = "198.51.100.20";

    for (int i = 0; i < 5; i++) {
      registerVia(clientA).andExpect(status().isAccepted());
    }
    registerVia(clientA)
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"));

    // Cùng proxy, IP client khác: bộ đếm riêng, chưa bị chặn.
    for (int i = 0; i < 5; i++) {
      registerVia(clientB).andExpect(status().isAccepted());
    }
    registerVia(clientB).andExpect(status().isTooManyRequests());
  }
}
