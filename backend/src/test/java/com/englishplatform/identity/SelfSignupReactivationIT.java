package com.englishplatform.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.internal.UserAccount;
import com.englishplatform.support.ApiTestSupport;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/**
 * Review U2 F1 (T215): đường ngừng/kích hoạt lại của giáo vụ không được bỏ qua bước xác thực email
 * hay đồng ý của người giám hộ với tài khoản tự đăng ký (FR-030, SEC-07).
 */
class SelfSignupReactivationIT extends ApiTestSupport {

  private UserAccount selfPendingVerification(LocalDate dob) {
    return users.save(
        UserAccount.selfRegistered(
            uniqueEmail(),
            "Người Tự Đăng Ký",
            dob,
            null,
            "Asia/Ho_Chi_Minh",
            passwordEncoder.encode(PASSWORD),
            clock.instant()));
  }

  private void changeStatus(TestUser admin, UserAccount user, String target, int expected)
      throws Exception {
    call(
            patch("/api/v1/users/" + user.getId() + "/status"),
            admin,
            "{\"status\":\"" + target + "\"}")
        .andExpect(status().is(expected));
  }

  @Test
  void pendingEmailVerificationCannotBeDeactivated() throws Exception {
    TestUser admin = user(Role.ADMIN);
    UserAccount pending = selfPendingVerification(LocalDate.of(2000, 1, 1));

    call(patch("/api/v1/users/" + pending.getId() + "/status"), admin, "{\"status\":\"INACTIVE\"}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

    assertThat(users.findById(pending.getId()).orElseThrow().getStatus())
        .isEqualTo(UserStatus.PENDING_EMAIL_VERIFICATION);
  }

  @Test
  void underSixteenSelfAccountReturnsToAwaitingConsentAfterReactivation() throws Exception {
    TestUser admin = user(Role.ADMIN);
    UserAccount child = selfPendingVerification(LocalDate.now().minusYears(13));
    child.verifyEmail(true);
    child = users.save(child);
    assertThat(child.getStatus()).isEqualTo(UserStatus.AWAITING_GUARDIAN_CONSENT);

    changeStatus(admin, child, "INACTIVE", 200);
    assertThat(users.findById(child.getId()).orElseThrow().getStatus())
        .isEqualTo(UserStatus.INACTIVE);

    changeStatus(admin, child, "ACTIVE", 200);
    assertThat(users.findById(child.getId()).orElseThrow().getStatus())
        .isEqualTo(UserStatus.AWAITING_GUARDIAN_CONSENT);

    mvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"email\":\"" + child.getEmail() + "\",\"password\":\"" + PASSWORD + "\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("GUARDIAN_CONSENT_PENDING"));
  }

  @Test
  void adultSelfAccountReactivatesToActive() throws Exception {
    TestUser admin = user(Role.ADMIN);
    UserAccount adult = selfPendingVerification(LocalDate.of(1995, 5, 5));
    adult.verifyEmail(false);
    adult = users.save(adult);

    changeStatus(admin, adult, "INACTIVE", 200);
    changeStatus(admin, adult, "ACTIVE", 200);

    assertThat(users.findById(adult.getId()).orElseThrow().getStatus())
        .isEqualTo(UserStatus.ACTIVE);
  }
}
