package cn.aiplatform.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import cn.aiplatform.organization.internal.application.command.DepartmentCommands;
import cn.aiplatform.organization.internal.application.command.InstitutionCommands;
import cn.aiplatform.organization.internal.domain.model.DepartmentFields;
import cn.aiplatform.organization.internal.domain.model.InstitutionFields;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.user.internal.application.UserCommands;
import cn.aiplatform.user.internal.application.UserQueries;
import cn.aiplatform.user.internal.domain.UserProfile;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.MockMvc;

/** F02功能验证专库，不清理或修改用户预览数据库。 */
@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser(username = "tester", authorities = "ORG_ADMIN")
@EnabledIfEnvironmentVariable(named = "F02_MYSQL_TEST", matches = "true")
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:mysql://127.0.0.1:43316/f02_function_test?connectionTimeZone=UTC",
      "spring.datasource.username=root",
      "spring.datasource.password=f01_local_test",
      "platform.bootstrap.username=f01admin",
      "platform.bootstrap.password=f01-integration-only"
    })
class UserFunctionTest {
  @Autowired MockMvc mvc;
  @Autowired InstitutionCommands institutions;
  @Autowired DepartmentCommands departments;
  @Autowired UserCommands users;
  @Autowired UserQueries queries;
  @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
  @MockitoSpyBean AuditTrail audit;

  private String code() {
    return "U" + UUID.randomUUID().toString().replace("-", "");
  }

  private String institution() {
    String c = code();
    return institutions
        .create(
            null, new InstitutionFields(c, "用户机构" + c, "BRANCH", null, null, null, null, null, 0))
        .id();
  }

  private UserProfile profile() {
    return new UserProfile("张三", null, "zhang@example.com", "+86 138-0000-0000", null);
  }

  @Test
  void lifecycleAndUniqueUsername() throws Exception {
    String org = institution(), name = code().toLowerCase();
    var a = users.create(" " + name.toUpperCase() + " ", org, null, profile());
    assertThat(a.username()).isEqualTo(name);
    mvc.perform(get("/api/v1/users/{id}", a.id()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.authenticationAvailable").value(false));
    mvc.perform(
            post("/api/v1/users")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"username\":\""
                        + name
                        + "\",\"displayName\":\"重复\",\"institutionId\":\""
                        + org
                        + "\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("USER_USERNAME_CONFLICT"));
    mvc.perform(
            post("/api/v1/users/{id}/disable", a.id())
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":0,\"reason\":\"离岗\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("DISABLED"));
    mvc.perform(
            post("/api/v1/users/{id}/enable", a.id())
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":0}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("USER_VERSION_CONFLICT"));
    mvc.perform(
            post("/api/v1/users/{id}/close", a.id())
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":1,\"reason\":\"离职\",\"confirmUsername\":\"错误\"}"))
        .andExpect(status().isBadRequest());
    mvc.perform(
            post("/api/v1/users/{id}/close", a.id())
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":1,\"reason\":\"离职\",\"confirmUsername\":\"" + name + "\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("CLOSED"));
    mvc.perform(
            post("/api/v1/users/{id}/enable", a.id())
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":2}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("USER_STATE_CONFLICT"));
  }

  @Test
  void invalidInputsAndUnknownFields() throws Exception {
    String org = institution();
    String base = "\"displayName\":\"姓名\",\"institutionId\":\"" + org + "\"";
    for (String extra :
        new String[] {
          "\"username\":\"1bad\"",
          "\"username\":\"valid.user\",\"email\":\"not-email\"",
          "\"username\":\"valid.user\",\"phone\":\"电话\"",
          "\"username\":\"valid.user\",\"status\":\"CLOSED\""
        })
      mvc.perform(
              post("/api/v1/users")
                  .with(csrf())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{" + base + "," + extra + "}"))
          .andExpect(status().isBadRequest());
    mvc.perform(get("/api/v1/users").param("pageSize", "101")).andExpect(status().isBadRequest());
    mvc.perform(get("/api/v1/users").param("departmentId", "missing").param("directOnly", "true"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void affiliationHistoryAndOrganizationReferences() throws Exception {
    String original = institution(), target = institution(), c = code();
    var department =
        departments.create(target, null, new DepartmentFields(c, "目标部门", null, null, null, 0));
    var a = users.create(code(), original, null, profile());
    mvc.perform(get("/api/v1/institutions/{id}", original))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.memberCount").value(1))
        .andExpect(jsonPath("$.data.membersAvailable").value(true));
    mvc.perform(
            post("/api/v1/users/{id}/organization", a.id())
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"version\":0,\"institutionId\":\""
                        + original
                        + "\",\"departmentId\":\""
                        + department.id()
                        + "\",\"reason\":\"非法跨机构\"}"))
        .andExpect(status().isConflict());
    users.move(a.id(), 0, target, department.id(), "调动");
    mvc.perform(get("/api/v1/users/{id}/organization-history", a.id()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(2));
    assertThat(queries.detail(a.id()).institutionId()).isEqualTo(target);
    mvc.perform(
            delete("/api/v1/institutions/{id}", original).with(csrf()).header("If-Match", "\"1\""))
        .andExpect(status().isConflict());
    mvc.perform(
            post("/api/v1/departments/{id}/disable", department.id())
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":1,\"reason\":\"成员阻断\"}"))
        .andExpect(status().isConflict());
  }

  @Test
  void chineseSearchPagingAndContactMask() throws Exception {
    String org = institution();
    for (int i = 0; i < 3; i++) users.create(code(), org, null, profile());
    mvc.perform(
            get("/api/v1/users")
                .param("institutionId", org)
                .param("keyword", "张")
                .param("pageSize", "2"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(3))
        .andExpect(jsonPath("$.data.items.length()").value(2))
        .andExpect(jsonPath("$.data.items[0].email").value("***"));
    mvc.perform(
            get("/api/v1/users")
                .param("institutionId", org)
                .param("pageNum", "2")
                .param("pageSize", "2"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.items.length()").value(1));
  }

  @Test
  void auditFailureRollsBackAccountAndHistory() {
    String org = institution(), name = code().toLowerCase();
    doThrow(new IllegalStateException("验证审计失败回滚"))
        .when(AopTestUtils.<AuditTrail>getUltimateTargetObject(audit))
        .record(any());
    assertThatThrownBy(() -> users.create(name, org, null, profile()))
        .isInstanceOf(IllegalStateException.class);
    assertThat(
            jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE username=?", Long.class, name))
        .isZero();
  }

  @Test
  void noOpAndEnableRevalidateOrganization() throws Exception {
    String institutionId = institution();
    var a = users.create(code(), institutionId, null, profile());
    users.state(a.id(), 0, cn.aiplatform.user.internal.domain.UserStatus.DISABLED, "离岗", null);
    users.state(a.id(), 1, cn.aiplatform.user.internal.domain.UserStatus.DISABLED, "重复操作", null);
    assertThat(queries.detail(a.id()).version()).isEqualTo(1);
    institutions.disable(institutionId, 1, "机构停用");
    mvc.perform(
            post("/api/v1/users/{id}/enable", a.id())
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":1}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("USER_ORGANIZATION_INVALID"));
  }

  @Test
  void subtreeAndDepartmentFilters() throws Exception {
    String root = institution(), code = code();
    var child =
        institutions.create(
            root,
            new InstitutionFields(code, "子机构" + code, "BRANCH", null, null, null, null, null, 0));
    users.create(code(), root, null, profile());
    users.create(code(), child.id(), null, profile());
    mvc.perform(get("/api/v1/users").param("institutionId", root))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(2));
    mvc.perform(
            get("/api/v1/users")
                .param("institutionId", root)
                .param("includeSubInstitutions", "false"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1));
    mvc.perform(get("/api/v1/users").param("institutionId", root).param("departmentId", "missing"))
        .andExpect(status().isBadRequest());
  }

  @Test
  @WithMockUser(username = "ordinary", authorities = "USER")
  void ordinaryIdentityCannotManageUsers() throws Exception {
    mvc.perform(get("/api/v1/users")).andExpect(status().isForbidden());
  }
}
