package cn.aiplatform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

/** 真实DB会话及CSRF，不使用绕过认证链的WithMockUser。 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "F03_MYSQL_TEST", matches = "true")
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:mysql://127.0.0.1:43316/f03_function_test?connectionTimeZone=UTC",
      "spring.datasource.username=root",
      "spring.datasource.password=f01_local_test",
      "platform.bootstrap.username=f03admin",
      "platform.bootstrap.password=F03.integration.password!",
      "platform.security.session.store=DB"
    })
class AuthenticationFunctionTest {
  @Test
  void ownLogoutAllAndBothDirectoryDeadlinesRejectOldSessions() throws Exception {
    var operator = admin();
    var user = newUser();
    String password = "Expiry.functional.password.2026";
    setup(operator, user.id(), password);
    var first = new Client();
    var second = new Client();
    first.csrf();
    String before = first.cookie.getValue();
    first.login("USER", user.username(), password);
    second.login("USER", user.username(), password);
    assertThat(first.cookie.getValue()).isNotEqualTo(before);
    assertThat(
            first
                .write("POST", "/api/v1/session/logout-all", java.util.Map.of())
                .getResponse()
                .getStatus())
        .isEqualTo(204);
    assertThat(data(second.getPath("/api/v1/session")).get("authenticated").asBoolean()).isFalse();
    first.login("USER", user.username(), password);
    jdbc.update(
        "UPDATE sys_auth_session s JOIN sys_auth_account a ON a.id=s.auth_account_id SET s.idle_expires_at=UTC_TIMESTAMP()-INTERVAL 1 SECOND WHERE a.subject_id=? AND s.state='ACTIVE'",
        user.id());
    assertThat(first.getPath("/api/v1/me").getResponse().getStatus()).isEqualTo(401);
    first.login("USER", user.username(), password);
    jdbc.update(
        "UPDATE sys_auth_session s JOIN sys_auth_account a ON a.id=s.auth_account_id SET s.absolute_expires_at=UTC_TIMESTAMP()-INTERVAL 1 SECOND WHERE a.subject_id=? AND s.state='ACTIVE'",
        user.id());
    assertThat(first.getPath("/api/v1/me").getResponse().getStatus()).isEqualTo(401);
  }

  @Test
  void legacyBootstrapBcryptIsAcceptedWithoutChangingStoredPassword() throws Exception {
    String username = "legacy_" + java.util.UUID.randomUUID().toString().replace("-", "");
    String password = "Legacy.bootstrap.password.2026";
    String hash =
        new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode(password);
    jdbc.update(
        "INSERT INTO sys_bootstrap_user(username,password_hash) VALUES(?,?)", username, hash);
    var client = new Client();
    assertThat(client.login("BOOTSTRAP", username, password).getResponse().getStatus())
        .isEqualTo(200);
    assertThat(
            jdbc.queryForObject(
                "SELECT password_hash FROM sys_bootstrap_user WHERE username=?",
                String.class,
                username))
        .isEqualTo(hash);
    assertThat(new Client().login("USER", username, password).getResponse().getStatus())
        .isEqualTo(401);
  }

  @Test
  void authenticationJsonIsBoundedBeforeDeserialization() throws Exception {
    var client = new Client();
    var response =
        client.write(
            "POST",
            "/api/v1/registration-applications",
            java.util.Map.of("description", "大".repeat(6000)));
    assertThat(response.getResponse().getStatus()).isEqualTo(413);
  }

  @Autowired cn.aiplatform.security.internal.application.AuthMaintenance maintenance;

  @Test
  void profileEditKeepsSessionButDisableRevokesAndMaintenanceRetainsAudit() throws Exception {
    var user = newUser();
    var operator = admin();
    String password = "Lifecycle.password.for.2026";
    setup(operator, user.id(), password);
    var client = new Client();
    client.login("USER", user.username(), password);
    var updated =
        fixture(
            () ->
                users.update(
                    user.id(),
                    user.version(),
                    new cn.aiplatform.user.internal.domain.UserProfile(
                        "更新姓名", null, null, null, null)));
    assertThat(data(client.getPath("/api/v1/session")).get("authenticated").asBoolean()).isTrue();
    var disabled =
        fixture(
            () ->
                users.state(
                    user.id(),
                    updated.version(),
                    cn.aiplatform.user.internal.domain.UserStatus.DISABLED,
                    "离岗验证",
                    null));
    assertThat(disabled.accessVersion()).isEqualTo(updated.accessVersion() + 1);
    assertThat(data(client.getPath("/api/v1/session")).get("authenticated").asBoolean()).isFalse();
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_auth_session s JOIN sys_auth_account a ON a.id=s.auth_account_id WHERE a.subject_id=? AND s.state='ACTIVE'",
                Long.class,
                user.id()))
        .isZero();
    fixture(
        () ->
            users.state(
                user.id(),
                disabled.version(),
                cn.aiplatform.user.internal.domain.UserStatus.ACTIVE,
                null,
                null));
    assertThat(client.login("USER", user.username(), password).getResponse().getStatus())
        .isEqualTo(200);
    long audits = jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log", Long.class);
    maintenance.runBatch();
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log", Long.class))
        .isGreaterThanOrEqualTo(audits);
  }

  @Test
  void malformedLoginIs400AndExpiredTicketCannotSetPassword() throws Exception {
    var client = new Client();
    assertThat(
            client
                .login("NOT_A_REALM", "valid.user", "arbitrary-password")
                .getResponse()
                .getStatus())
        .isEqualTo(400);
    var user = newUser();
    var operator = admin();
    var issued =
        operator.write(
            "POST",
            "/api/v1/users/" + user.id() + "/password-tickets",
            java.util.Map.of("version", 0, "purpose", "INITIAL_PASSWORD", "reason", "过期链接验证"));
    String url = data(issued).get("setupUrl").asText();
    String token = url.substring(url.indexOf("token=") + 6);
    jdbc.update(
        "UPDATE sys_auth_ticket t JOIN sys_auth_account a ON a.id=t.auth_account_id SET t.expires_at=UTC_TIMESTAMP()-INTERVAL 1 SECOND WHERE a.subject_id=?",
        user.id());
    assertThat(
            new Client()
                .write(
                    "POST",
                    "/api/v1/auth/password-tickets/consume",
                    java.util.Map.of(
                        "token",
                        token,
                        "newPassword",
                        "Expired.ticket.password.2026",
                        "confirmPassword",
                        "Expired.ticket.password.2026"))
                .getResponse()
                .getStatus())
        .isEqualTo(400);
  }

  @Test
  void resetImmediatelyRevokesOldPasswordAndAllDevices() throws Exception {
    var user = newUser();
    var operator = admin();
    String password = "Reset.before.password.2026";
    setup(operator, user.id(), password);
    var first = new Client();
    var second = new Client();
    assertThat(first.login("USER", user.username(), password).getResponse().getStatus())
        .isEqualTo(200);
    assertThat(second.login("USER", user.username(), password).getResponse().getStatus())
        .isEqualTo(200);
    long version =
        data(operator.getPath("/api/v1/users/" + user.id() + "/authentication"))
            .get("version")
            .asLong();
    var issued =
        operator.write(
            "POST",
            "/api/v1/users/" + user.id() + "/password-tickets",
            java.util.Map.of("version", version, "purpose", "RESET_PASSWORD", "reason", "重置功能验证"));
    assertThat(issued.getResponse().getStatus()).isEqualTo(201);
    assertThat(data(first.getPath("/api/v1/session")).get("authenticated").asBoolean()).isFalse();
    assertThat(data(second.getPath("/api/v1/session")).get("authenticated").asBoolean()).isFalse();
    assertThat(new Client().login("USER", user.username(), password).getResponse().getStatus())
        .isEqualTo(401);
  }

  @Test
  void accountForceLogoutAllowsLaterLoginAndMissingUserReturns404() throws Exception {
    var user = newUser();
    var operator = admin();
    String password = "Account.force.password.2026";
    setup(operator, user.id(), password);
    var first = new Client();
    var second = new Client();
    first.login("USER", user.username(), password);
    second.login("USER", user.username(), password);
    var summary = data(operator.getPath("/api/v1/users/" + user.id() + "/authentication"));
    var response =
        operator.write(
            "POST",
            "/api/v1/auth/online-users/"
                + summary.get("authAccountId").asText()
                + "/force-logout-all",
            java.util.Map.of(
                "version",
                summary.get("version").asLong(),
                "reason",
                "账号强退验证",
                "confirmSelf",
                false));
    assertThat(response.getResponse().getStatus()).isEqualTo(200);
    assertThat(data(response).get("revokedCount").asInt()).isEqualTo(2);
    assertThat(data(first.getPath("/api/v1/session")).get("authenticated").asBoolean()).isFalse();
    assertThat(data(second.getPath("/api/v1/session")).get("authenticated").asBoolean()).isFalse();
    assertThat(new Client().login("USER", user.username(), password).getResponse().getStatus())
        .isEqualTo(200);
    assertThat(
            operator
                .getPath("/api/v1/users/" + java.util.UUID.randomUUID() + "/authentication")
                .getResponse()
                .getStatus())
        .isEqualTo(404);
  }

  @Test
  void fiveWrongPasswordsTemporarilyLockLocalCredential() throws Exception {
    var user = newUser();
    String password = "Lockout.correct.password.2026";
    setup(admin(), user.id(), password);
    var client = new Client();
    for (int i = 0; i < 5; i++)
      assertThat(client.login("USER", user.username(), "wrong").getResponse().getStatus())
          .isEqualTo(401);
    assertThat(client.login("USER", user.username(), password).getResponse().getStatus())
        .isEqualTo(401);
  }

  @Test
  void ordinaryLogoutEndsManagementDirectoryAndCsrfIsRequired() throws Exception {
    var operator = admin();
    var cookie = operator.cookie;
    assertThat(
            mvc.perform(post("/api/v1/session/logout").cookie(cookie))
                .andReturn()
                .getResponse()
                .getStatus())
        .isEqualTo(403);
    operator.write("POST", "/api/v1/session/logout", java.util.Map.of());
    String raw =
        new String(
            java.util.Base64.getDecoder().decode(cookie.getValue()),
            java.nio.charset.StandardCharsets.UTF_8);
    assertThat(
            jdbc.queryForObject(
                "SELECT state FROM sys_auth_session WHERE repository_session_id=?",
                String.class,
                raw))
        .isEqualTo("ENDED");
    assertThat(data(operator.getPath("/api/v1/session")).get("authenticated").asBoolean())
        .isFalse();
  }

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

  class Client {
    Cookie cookie;
    String csrfHeader, csrfToken;

    void remember(MvcResult result) {
      var value = result.getResponse().getCookie("SESSION");
      if (value != null) cookie = value;
    }

    void csrf() throws Exception {
      var request = get("/api/v1/session/csrf");
      if (cookie != null) request.cookie(cookie);
      var result = mvc.perform(request).andExpect(status().isOk()).andReturn();
      remember(result);
      var data = json.readTree(result.getResponse().getContentAsString()).get("data");
      csrfHeader = data.get("headerName").asText();
      csrfToken = data.get("token").asText();
    }

    MvcResult login(String realm, String username, String password) throws Exception {
      csrf();
      var request =
          post("/api/v1/session/login")
              .header(csrfHeader, csrfToken)
              .contentType("application/x-www-form-urlencoded")
              .param("realm", realm)
              .param("username", username)
              .param("password", password);
      if (cookie != null) request.cookie(cookie);
      org.springframework.security.test.context.TestSecurityContextHolder.clearContext();
      var result = mvc.perform(request).andReturn();
      remember(result);
      return result;
    }

    MvcResult write(String method, String path, Object body) throws Exception {
      csrf();
      var request =
          org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request(
                  org.springframework.http.HttpMethod.valueOf(method), path)
              .header(csrfHeader, csrfToken)
              .contentType("application/json")
              .content(json.writeValueAsString(body));
      if (cookie != null) request.cookie(cookie);
      org.springframework.security.test.context.TestSecurityContextHolder.clearContext();
      var result = mvc.perform(request).andReturn();
      remember(result);
      return result;
    }

    MvcResult getPath(String path) throws Exception {
      var request = get(path);
      if (cookie != null) request.cookie(cookie);
      org.springframework.security.test.context.TestSecurityContextHolder.clearContext();
      var result = mvc.perform(request).andReturn();
      remember(result);
      return result;
    }
  }

  @Autowired
  cn.aiplatform.organization.internal.application.command.InstitutionCommands institutions;

  @Autowired cn.aiplatform.user.internal.application.UserCommands users;

  /** 仅给独立库直接创建/修改测试夹具；真实HTTP始终重新经过Cookie/认证链。 */
  private static <T> T fixture(java.util.function.Supplier<T> operation) {
    var context = org.springframework.security.core.context.SecurityContextHolder.getContext();
    var before = context.getAuthentication();
    cn.aiplatform.shared.security.ActorIdentity actor =
        () -> new cn.aiplatform.shared.security.ActorIdentity.Subject("BOOTSTRAP", null);
    context.setAuthentication(
        org.springframework.security.authentication.UsernamePasswordAuthenticationToken
            .authenticated(actor, "", java.util.List.of()));
    try {
      return operation.get();
    } finally {
      org.springframework.security.core.context.SecurityContextHolder.getContext()
          .setAuthentication(before);
    }
  }

  private String unique() {
    return "f03_" + java.util.UUID.randomUUID().toString().replace("-", "");
  }

  protected cn.aiplatform.user.internal.domain.UserAccount newUser() {
    String name = unique();
    var org =
        fixture(
            () ->
                institutions.create(
                    null,
                    new cn.aiplatform.organization.internal.domain.model.InstitutionFields(
                        name, "认证机构" + name, "BRANCH", null, null, null, null, null, 0)));
    return fixture(
        () ->
            users.create(
                name,
                org.id(),
                null,
                new cn.aiplatform.user.internal.domain.UserProfile(
                    "认证用户", null, null, null, null)));
  }

  protected Client admin() throws Exception {
    var client = new Client();
    assertThat(
            client
                .login("BOOTSTRAP", "f03admin", "F03.integration.password!")
                .getResponse()
                .getStatus())
        .isEqualTo(200);
    return client;
  }

  protected tools.jackson.databind.JsonNode data(MvcResult result) throws Exception {
    return json.readTree(result.getResponse().getContentAsString()).get("data");
  }

  protected String setup(Client admin, String userId, String password) throws Exception {
    var summary = admin.getPath("/api/v1/users/" + userId + "/authentication");
    long version = data(summary).get("version").asLong();
    var issued =
        admin.write(
            "POST",
            "/api/v1/users/" + userId + "/password-tickets",
            java.util.Map.of(
                "version", version, "purpose", "INITIAL_PASSWORD", "reason", "功能验证设置凭据"));
    assertThat(issued.getResponse().getStatus())
        .as(issued.getResponse().getContentAsString())
        .isEqualTo(201);
    String url = data(issued).get("setupUrl").asText();
    String token = url.substring(url.indexOf("token=") + 6);
    var anonymous = new Client();
    assertThat(
            anonymous
                .write(
                    "POST",
                    "/api/v1/auth/password-tickets/consume",
                    java.util.Map.of(
                        "token", token, "newPassword", password, "confirmPassword", password))
                .getResponse()
                .getStatus())
        .isEqualTo(204);
    return token;
  }

  @Test
  void databaseSessionLoginAndPublicStateWork() throws Exception {
    var client = new Client();
    assertThat(client.getPath("/api/v1/auth/options").getResponse().getStatus()).isEqualTo(200);
    var result = client.login("BOOTSTRAP", "f03admin", "F03.integration.password!");
    assertThat(result.getResponse().getStatus())
        .as(result.getResponse().getContentAsString())
        .isEqualTo(200);
    var state = client.getPath("/api/v1/session");
    assertThat(
            json.readTree(state.getResponse().getContentAsString())
                .get("data")
                .get("authenticated")
                .asBoolean())
        .isTrue();
    assertThat(client.getPath("/api/v1/auth/online-sessions").getResponse().getStatus())
        .isEqualTo(200);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION", Long.class)).isPositive();
  }

  @Test
  void ordinaryUserPasswordSetupAndRoleIsolation() throws Exception {
    var user = newUser();
    var administrator = admin();
    String password = "Correct.中文密码.123456789";
    String token = setup(administrator, user.id(), password);
    var client = new Client();
    var login = client.login("USER", user.username(), password);
    assertThat(login.getResponse().getStatus())
        .as(login.getResponse().getContentAsString())
        .isEqualTo(200);
    assertThat(data(login).get("role").asText()).isEqualTo("BASIC_USER");
    assertThat(client.getPath("/api/v1/me").getResponse().getStatus()).isEqualTo(200);
    assertThat(client.getPath("/api/v1/users").getResponse().getStatus()).isEqualTo(403);
    assertThat(
            new Client()
                .write(
                    "POST",
                    "/api/v1/auth/password-tickets/consume",
                    java.util.Map.of(
                        "token", token, "newPassword", password, "confirmPassword", password))
                .getResponse()
                .getStatus())
        .isEqualTo(400);
  }

  @Test
  void forceOneSessionDoesNotKillOtherDeviceAndOldCookieCannotRevive() throws Exception {
    var user = newUser();
    var administrator = admin();
    String password = "Correct.password.123456789";
    setup(administrator, user.id(), password);
    var first = new Client();
    var second = new Client();
    assertThat(first.login("USER", user.username(), password).getResponse().getStatus())
        .isEqualTo(200);
    assertThat(second.login("USER", user.username(), password).getResponse().getStatus())
        .isEqualTo(200);
    String account =
        data(administrator.getPath("/api/v1/users/" + user.id() + "/authentication"))
            .get("authAccountId")
            .asText();
    var list = administrator.getPath("/api/v1/auth/online-sessions?authAccountId=" + account);
    var row = data(list).get("items").get(0);
    String id = row.get("id").asText();
    assertThat(
            administrator
                .write(
                    "POST",
                    "/api/v1/auth/online-sessions/" + id + "/force-logout",
                    java.util.Map.of(
                        "version",
                        row.get("version").asLong(),
                        "reason",
                        "功能验证单设备强退",
                        "confirmSelf",
                        false))
                .getResponse()
                .getStatus())
        .isEqualTo(200);
    var firstState = first.getPath("/api/v1/session");
    var secondState = second.getPath("/api/v1/session");
    assertThat(
            data(firstState).get("authenticated").asBoolean()
                ^ data(secondState).get("authenticated").asBoolean())
        .isTrue();
    assertThat(administrator.getPath("/api/v1/auth/online-users").getResponse().getStatus())
        .isEqualTo(200);
  }

  @Test
  void registrationApprovalCreatesExactlyOneUserWithOrganization() throws Exception {
    var administrator = admin();
    var policy = data(administrator.getPath("/api/v1/auth/policy"));
    assertThat(
            administrator
                .write(
                    "PATCH",
                    "/api/v1/auth/policy",
                    java.util.Map.of(
                        "version",
                        policy.get("version").asLong(),
                        "registrationMode",
                        "APPROVAL",
                        "reason",
                        "功能验证开放审核注册"))
                .getResponse()
                .getStatus())
        .isEqualTo(200);
    String username = unique();
    var anonymous = new Client();
    var application =
        java.util.Map.of(
            "username",
            username,
            "displayName",
            "申请用户",
            "email",
            "application@example.com",
            "description",
            "功能验证申请");
    assertThat(
            anonymous
                .write("POST", "/api/v1/registration-applications", application)
                .getResponse()
                .getStatus())
        .isEqualTo(202);
    assertThat(
            anonymous
                .write("POST", "/api/v1/registration-applications", application)
                .getResponse()
                .getStatus())
        .isEqualTo(202);
    var page = data(administrator.getPath("/api/v1/registration-applications?keyword=" + username));
    assertThat(page.get("total").asLong()).isEqualTo(1);
    var record = page.get("items").get(0);
    var target = newUser();
    String path = "/api/v1/registration-applications/" + record.get("id").asText() + "/approve";
    var input =
        java.util.Map.of("version", 0, "institutionId", target.institutionId(), "reason", "资料核验通过");
    assertThat(administrator.write("POST", path, input).getResponse().getStatus()).isEqualTo(200);
    assertThat(administrator.write("POST", path, input).getResponse().getStatus()).isEqualTo(409);
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE username=?", Long.class, username))
        .isEqualTo(1L);
  }

  @Test
  void changePasswordRevokesOldSessionsAndKeepsOldBootstrapCredentials() throws Exception {
    var administrator = admin();
    var user = newUser();
    String old = "Old.password.123456789", changed = "New.password.123456789";
    setup(administrator, user.id(), old);
    var client = new Client();
    assertThat(client.login("USER", user.username(), old).getResponse().getStatus()).isEqualTo(200);
    assertThat(
            client
                .write(
                    "POST",
                    "/api/v1/me/password",
                    java.util.Map.of(
                        "currentPassword", old, "newPassword", changed, "confirmPassword", changed))
                .getResponse()
                .getStatus())
        .isEqualTo(204);
    assertThat(new Client().login("USER", user.username(), old).getResponse().getStatus())
        .isEqualTo(401);
    assertThat(new Client().login("USER", user.username(), changed).getResponse().getStatus())
        .isEqualTo(200);
    assertThat(administrator.getPath("/api/v1/auth/policy").getResponse().getStatus())
        .isEqualTo(200);
  }
}
