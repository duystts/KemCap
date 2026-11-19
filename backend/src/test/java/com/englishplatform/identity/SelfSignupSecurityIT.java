package com.englishplatform.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.support.ApiTestSupport;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Ba endpoint public mới chỉ nằm dưới {@code /api/v1/auth/}, không cấp phiên; endpoint 002 khác cần
 * đăng nhập (NFR-SEC-01, NFR-SEC-11).
 */
class SelfSignupSecurityIT extends ApiTestSupport {

  private ResultActions postJson(String path, String json) throws Exception {
    return mvc.perform(
        post(path)
            .with(
                r -> {
                  r.setRemoteAddr("10.8.0.1");
                  return r;
                })
            .contentType(MediaType.APPLICATION_JSON)
            .content(json));
  }

  private String validRegistration() {
    return "{\"fullName\":\"Khách\",\"email\":\""
        + uniqueEmail()
        + "\",\"dateOfBirth\":\"2000-01-01\",\"password\":\""
        + PASSWORD
        + "\",\"acceptedPolicyVersion\":\""
        + privacy.policyVersion()
        + "\",\"timezone\":\"Asia/Ho_Chi_Minh\"}";
  }

  private static void assertNoSession(MockHttpServletResponse response) throws Exception {
    assertThat(response.getHeader("Set-Cookie")).isNull();
    assertThat(response.getContentAsString()).doesNotContain("accessToken");
  }

  @Test
  void publicEndpointsWorkWithoutTokenAndNeverOpenASession() throws Exception {
    assertNoSession(
        postJson("/api/v1/auth/register", validRegistration())
            .andExpect(status().isAccepted())
            .andReturn()
            .getResponse());
    assertNoSession(
        postJson("/api/v1/auth/verify-email", "{\"token\":\"khong-dung\"}")
            .andExpect(status().isGone())
            .andReturn()
            .getResponse());
    assertNoSession(
        postJson("/api/v1/auth/resend-verification", "{\"email\":\"" + uniqueEmail() + "\"}")
            .andExpect(status().isAccepted())
            .andReturn()
            .getResponse());
  }

  @Test
  void malformedBodiesGet400WithFieldErrors() throws Exception {
    for (String[] c :
        List.of(
            new String[] {"/api/v1/auth/register", "{\"email\":\"" + uniqueEmail() + "\"}"},
            new String[] {
              "/api/v1/auth/register", validRegistration().replaceFirst("@test.local", "")
            },
            new String[] {"/api/v1/auth/verify-email", "{}"},
            new String[] {"/api/v1/auth/resend-verification", "{\"email\":\"khong-phai-email\"}"},
            new String[] {"/api/v1/auth/resend-verification", "{}"})) {
      postJson(c[0], c[1])
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
          .andExpect(jsonPath("$.errors").isArray())
          .andExpect(jsonPath("$.errors[0].field").exists());
    }
  }

  @Test
  void other002EndpointsRequireAuthentication() throws Exception {
    for (String path : List.of("/api/v1/me/student-status", "/api/v1/users?source=SELF")) {
      mvc.perform(get(path))
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }
  }
}
