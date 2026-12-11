package cn.aiplatform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;

import cn.aiplatform.security.internal.application.port.SessionStorage;
import cn.aiplatform.shared.audit.AuditTrail;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;

/** 仅在独立数据库注入确定性故障，验证功能失败结果，不代表完整恢复专项。 */
@TestPropertySource(
    properties =
        "spring.datasource.url=jdbc:mysql://127.0.0.1:43316/f03_failure_function_test?connectionTimeZone=UTC")
class AuthenticationFailureFunctionTest extends AuthenticationFunctionTest {
  @MockitoSpyBean AuditTrail audit;
  @MockitoSpyBean SessionStorage storage;
  @MockitoSpyBean cn.aiplatform.security.internal.application.port.AuthPolicyStore policyStore;

  @Test
  void publicAuthenticationOptionsReturns503WhenDatabaseIsUnavailable() throws Exception {
    doThrow(new org.springframework.dao.DataAccessResourceFailureException("仅测试存储不可用"))
        .when(
            AopTestUtils
                .<cn.aiplatform.security.internal.application.port.AuthPolicyStore>
                    getUltimateTargetObject(policyStore))
        .find();
    var response = new Client().getPath("/api/v1/auth/options");
    assertThat(response.getResponse().getStatus()).isEqualTo(503);
  }

  @Test
  void registrationAuditFailureRollsBackNewUserAndCanRetry() throws Exception {
    var admin = admin();
    var policy = data(admin.getPath("/api/v1/auth/policy"));
    admin.write(
        "PATCH",
        "/api/v1/auth/policy",
        Map.of(
            "version",
            policy.get("version").asLong(),
            "registrationMode",
            "APPROVAL",
            "reason",
            "审批失败验证"));
    String username = "rollback." + java.util.UUID.randomUUID().toString().replace("-", "");
    new Client()
        .write(
            "POST",
            "/api/v1/registration-applications",
            Map.of(
                "username",
                username,
                "displayName",
                "回滚申请人",
                "email",
                "rollback@example.com",
                "description",
                "审批原子性功能验证"));
    String id =
        jdbc.queryForObject(
            "SELECT id FROM sys_registration_application WHERE username=? AND state='PENDING'",
            String.class,
            username);
    var orgUser = newUser();
    var input = Map.of("version", 0, "institutionId", orgUser.institutionId(), "reason", "已人工核验归属");
    doThrow(new IllegalStateException("仅测试审计失败"))
        .when(AopTestUtils.<AuditTrail>getUltimateTargetObject(audit))
        .record(argThat(event -> "REGISTRATION_APPROVED".equals(event.action())));
    assertThat(
            admin
                .write("POST", "/api/v1/registration-applications/" + id + "/approve", input)
                .getResponse()
                .getStatus())
        .isEqualTo(500);
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE username=?", Long.class, username))
        .isZero();
    assertThat(
            jdbc.queryForObject(
                "SELECT state FROM sys_registration_application WHERE id=?", String.class, id))
        .isEqualTo("PENDING");
    org.mockito.Mockito.reset(AopTestUtils.<AuditTrail>getUltimateTargetObject(audit));
    assertThat(
            admin
                .write("POST", "/api/v1/registration-applications/" + id + "/approve", input)
                .getResponse()
                .getStatus())
        .isEqualTo(200);
  }

  @Test
  void failedRepositoryDeleteDoesNotRestoreRevokedSessionAndMaintenanceRetries() throws Exception {
    var operator = admin();
    var user = newUser();
    String password = "Repository.retry.password.2026";
    setup(operator, user.id(), password);
    var client = new Client();
    client.login("USER", user.username(), password);
    var page = data(operator.getPath("/api/v1/auth/online-sessions?keyword=" + user.username()));
    var row = page.get("items").get(0);
    String id = row.get("id").asText();
    doThrow(new IllegalStateException("仅测试仓库删除故障")).when(storage).delete(anyString());
    assertThat(
            operator
                .write(
                    "POST",
                    "/api/v1/auth/online-sessions/" + id + "/force-logout",
                    Map.of(
                        "version",
                        row.get("version").asLong(),
                        "reason",
                        "删除失败验证",
                        "confirmSelf",
                        false))
                .getResponse()
                .getStatus())
        .isEqualTo(200);
    assertThat(
            jdbc.queryForObject("SELECT state FROM sys_auth_session WHERE id=?", String.class, id))
        .isEqualTo("REVOKED");
    assertThat(data(client.getPath("/api/v1/session")).get("authenticated").asBoolean()).isFalse();
    org.mockito.Mockito.reset(storage);
    maintenance.runBatch();
    assertThat(
            jdbc.queryForObject(
                "SELECT repository_deleted FROM sys_auth_session WHERE id=?", Boolean.class, id))
        .isTrue();
  }
}
