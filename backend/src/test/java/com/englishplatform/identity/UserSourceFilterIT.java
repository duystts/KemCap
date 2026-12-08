package com.englishplatform.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.englishplatform.identity.internal.UserAccount;
import com.englishplatform.support.ApiTestSupport;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Giáo vụ lọc người dùng theo nguồn và trạng thái chờ xác thực (FR-S06, R-10). */
class UserSourceFilterIT extends ApiTestSupport {

  private UserAccount selfAccount(boolean verified) {
    UserAccount account =
        UserAccount.selfRegistered(
            uniqueEmail(),
            "Tự Đăng Ký",
            LocalDate.of(2000, 1, 1),
            null,
            "Asia/Ho_Chi_Minh",
            passwordEncoder.encode(PASSWORD),
            clock.instant());
    if (verified) {
      account.verifyEmail(false);
    }
    return users.save(account);
  }

  private List<String> ids(TestUser admin, String query) throws Exception {
    String body =
        call(get("/api/v1/users" + query), admin)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$[*].id");
  }

  @Test
  void sourceFilterSeparatesSelfSignupsFromAdminCreatedAccounts() throws Exception {
    TestUser admin = user(Role.ADMIN);
    UserAccount self = selfAccount(true);
    UserAccount adminCreated = activeAccount(Role.STUDENT);

    assertThat(ids(admin, "?source=SELF"))
        .contains(self.getId().toString())
        .doesNotContain(adminCreated.getId().toString(), admin.id().toString());
    assertThat(ids(admin, "?source=ADMIN"))
        .contains(adminCreated.getId().toString(), admin.id().toString())
        .doesNotContain(self.getId().toString());
    call(get("/api/v1/users/" + self.getId()), admin)
        .andExpect(jsonPath("$.signupSource").value("SELF"));
  }

  @Test
  void pendingEmailVerificationIsFilterable() throws Exception {
    TestUser admin = user(Role.ADMIN);
    UserAccount pending = selfAccount(false);
    UserAccount active = selfAccount(true);

    assertThat(ids(admin, "?status=PENDING_EMAIL_VERIFICATION&source=SELF&role=STUDENT"))
        .contains(pending.getId().toString())
        .doesNotContain(active.getId().toString());
  }

  @Test
  void creatingUserWithSelfSignupEmailPointsToExistingAccount() throws Exception {
    TestUser admin = user(Role.ADMIN);
    UserAccount self = selfAccount(true);

    call(
            post("/api/v1/users"),
            admin,
            "{\"email\":\""
                + self.getEmail().toUpperCase()
                + "\",\"fullName\":\"Trùng\",\"role\":\"STUDENT\",\"dateOfBirth\":\"2000-01-01\"}")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"))
        .andExpect(jsonPath("$.existingUserId").value(self.getId().toString()));
  }
}
