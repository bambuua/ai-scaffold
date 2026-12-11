package cn.aiplatform.authorization;

import static org.assertj.core.api.Assertions.assertThat;

import cn.aiplatform.authorization.internal.menu.application.MenuService;
import cn.aiplatform.authorization.internal.rbac.application.RoleCommands;
import cn.aiplatform.authorization.internal.rbac.application.RoleStore;
import cn.aiplatform.authorization.internal.rbac.application.UserRoleCommands;
import cn.aiplatform.authorization.internal.resource.application.ResourceGrants;
import cn.aiplatform.authorization.internal.scope.application.DataScopeCommands;
import cn.aiplatform.authorization.internal.scope.domain.DataScopeRule;
import cn.aiplatform.authorization.internal.scope.domain.DataScopeRule.ResourceType;
import cn.aiplatform.authorization.internal.scope.domain.DataScopeRule.ScopeKind;
import cn.aiplatform.organization.internal.application.command.InstitutionCommands;
import cn.aiplatform.organization.internal.domain.model.InstitutionFields;
import cn.aiplatform.user.internal.application.UserCommands;
import cn.aiplatform.user.internal.domain.UserAccount;
import cn.aiplatform.user.internal.domain.UserProfile;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

/** 隔离库中用真实登录和 HTTP 验证范围从网关到数据库的完整链路。 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "F05_MYSQL_TEST", matches = "true")
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:mysql://127.0.0.1:43316/f05_scope_function_test?connectionTimeZone=UTC",
      "spring.datasource.username=root",
      "spring.datasource.password=f01_local_test",
      "platform.bootstrap.username=f05admin",
      "platform.bootstrap.password=F05.integration.password!",
      "platform.security.session.store=DB"
    })
class DataScopeFunctionTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired javax.sql.DataSource dataSource;
  @Autowired RoleCommands roles;
  @Autowired RoleStore roleStore;
  @Autowired MenuService menus;
  @Autowired ResourceGrants grants;
  @Autowired DataScopeCommands scopes;
  @Autowired UserRoleCommands assignments;
  @Autowired UserCommands users;
  @Autowired InstitutionCommands institutions;
  @Autowired cn.aiplatform.organization.internal.application.command.DepartmentCommands departments;

  @BeforeEach
  void isolate() throws Exception {
    try (var connection = dataSource.getConnection()) {
      assertThat(connection.getCatalog())
          .isIn(
              "f05_scope_function_test",
              "f05_scope_redis_function_test",
              "f06_org_function_test",
              "f06_org_redis_function_test");
    }
    RbacFunctionTest.bootstrap();
  }

  @AfterEach
  void clear() {
    org.springframework.security.core.context.SecurityContextHolder.clearContext();
  }

  @Test
  void cannotCombineRolesAndSameRoleFiltersCountsAndDetails() throws Exception {
    UserAccount principal = createUser();
    UserAccount outside = createUser();
    String apiRole = roles.create(unique(), "仅授接口", null, 0).id();
    String rangeRole = roles.create(unique(), "仅授范围", null, 0).id();
    var apiIds =
        grants.activeApis().stream()
            .filter(
                a ->
                    a.method().equals("GET")
                        && Set.of("/api/v1/users", "/api/v1/users/{id}").contains(a.path()))
            .map(a -> a.id())
            .collect(java.util.stream.Collectors.toSet());
    assertThat(apiIds).hasSize(2);
    grants.save(
        apiRole, roleStore.revision(), menus.revision(), Set.of(), Set.of(), apiIds, "测试精确读取");
    var rule = new DataScopeRule(ResourceType.USER, ScopeKind.OWN_INSTITUTION, "", true);
    scopes.save(rangeRole, roleStore.revision(), Set.of(rule), "单独配置范围");
    assignments.replace(principal.id(), Set.of(apiRole, rangeRole), roleStore.revision(), "配置测试角色");
    var client = login(principal);
    assertThat(client.getPath("/api/v1/users").getResponse().getStatus()).isEqualTo(403);
    RbacFunctionTest.bootstrap();
    scopes.save(apiRole, roleStore.revision(), Set.of(rule), "同角色配置范围");
    var list = client.getPath("/api/v1/users");
    assertThat(list.getResponse().getStatus()).isEqualTo(200);
    var body = client.data(list);
    assertThat(body.get("total").asInt()).isEqualTo(1);
    assertThat(body.get("items").get(0).get("id").asText()).isEqualTo(principal.id());
    assertThat(client.getPath("/api/v1/users/" + outside.id()).getResponse().getStatus())
        .isEqualTo(404);
    assertThat(client.getPath("/api/v1/users/" + principal.id()).getResponse().getStatus())
        .isEqualTo(200);
    RbacFunctionTest.bootstrap();
    scopes.save(apiRole, roleStore.revision(), Set.of(), "验证立即撤权");
    assertThat(client.getPath("/api/v1/users").getResponse().getStatus()).isEqualTo(403);
  }

  @Test
  void openReadRequiresSameRoleAndDoesNotAuthorizeOtherEndpoints() throws Exception {
    var principal = createUser();
    var outside = createUser();
    String apiRole = roles.create(unique(), "开放用户列表", null, 0).id();
    String otherRole = roles.create(unique(), "单独开放用户", null, 0).id();
    var listApi =
        grants.activeApis().stream()
            .filter(api -> api.method().equals("GET") && api.path().equals("/api/v1/users"))
            .findFirst()
            .orElseThrow();
    grants.save(
        apiRole,
        roleStore.revision(),
        menus.revision(),
        Set.of(),
        Set.of(),
        Set.of(listApi.id()),
        "仅授权列表");
    scopes.save(otherRole, roleStore.revision(), Set.of(), "配置独立开放", Set.of(ResourceType.USER));
    assignments.replace(
        principal.id(), Set.of(apiRole, otherRole), roleStore.revision(), "验证开放须同一角色");
    var client = login(principal);
    assertThat(client.getPath("/api/v1/users").getResponse().getStatus()).isEqualTo(403);
    var limited = Set.of(new DataScopeRule(ResourceType.USER, ScopeKind.SELF, "", false));
    RbacFunctionTest.bootstrap();
    scopes.save(apiRole, roleStore.revision(), limited, "开放用户列表查询", Set.of(ResourceType.USER));
    var page = client.data(client.getPath("/api/v1/users"));
    assertThat(page.get("total").asInt()).isGreaterThanOrEqualTo(2);
    assertThat(client.getPath("/api/v1/users/" + outside.id()).getResponse().getStatus())
        .isEqualTo(403);
    RbacFunctionTest.bootstrap();
    scopes.save(apiRole, roleStore.revision(), limited, "恢复仅本人范围", Set.of());
    assertThat(client.data(client.getPath("/api/v1/users")).get("total").asInt()).isEqualTo(1);
  }

  UserAccount createUser() {
    String code = unique();
    var org =
        institutions.create(
            null, new InstitutionFields(code, code, "BRANCH", null, null, null, null, null, 0));
    return users.create(code, org.id(), null, new UserProfile("范围验证", null, null, null, null));
  }

  @Test
  void organizationListDetailAndWorkbookHonorSameScope() throws Exception {
    var account = createUser();
    var outside = createUser();
    String role = roles.create(unique(), "机构及导出范围", null, 0).id();
    var apiIds =
        grants.activeApis().stream()
            .filter(
                a ->
                    a.method().equals("GET")
                        && Set.of(
                                "/api/v1/institutions",
                                "/api/v1/institutions/{id}",
                                "/api/v1/organization-exports")
                            .contains(a.path()))
            .map(a -> a.id())
            .collect(java.util.stream.Collectors.toSet());
    assertThat(apiIds).hasSize(3);
    grants.save(
        role, roleStore.revision(), menus.revision(), Set.of(), Set.of(), apiIds, "授权机构读取和导出");
    scopes.save(
        role,
        roleStore.revision(),
        Set.of(
            new DataScopeRule(
                ResourceType.INSTITUTION, ScopeKind.INSTITUTION, account.institutionId(), true)),
        "限定机构子树");
    assignments.replace(account.id(), Set.of(role), roleStore.revision(), "配置机构测试角色");
    var client = login(account);
    assertThat(client.data(client.getPath("/api/v1/institutions")).get("total").asInt())
        .isEqualTo(1);
    assertThat(
            client
                .getPath("/api/v1/institutions/" + outside.institutionId())
                .getResponse()
                .getStatus())
        .isEqualTo(404);
    var response = client.getPath("/api/v1/organization-exports").getResponse();
    assertThat(response.getStatus()).isEqualTo(200);
    try (var book =
        org.apache.poi.ss.usermodel.WorkbookFactory.create(
            new java.io.ByteArrayInputStream(response.getContentAsByteArray()))) {
      assertThat(book.getSheetAt(0).getPhysicalNumberOfRows()).isEqualTo(2);
      assertThat(book.getSheetAt(1).getPhysicalNumberOfRows()).isEqualTo(1);
    }
  }

  @Test
  void departmentSubtreeAndPreviewUseCurrentHierarchy() throws Exception {
    var principal = createUser();
    var root = departments.create(principal.institutionId(), null, departmentFields());
    var child = departments.create(principal.institutionId(), root.id(), departmentFields());
    var sibling = departments.create(principal.institutionId(), null, departmentFields());
    String role = roles.create(unique(), "部门子树读取", null, 0).id();
    var apiIds =
        grants.activeApis().stream()
            .filter(
                a ->
                    a.method().equals("GET")
                        && Set.of("/api/v1/departments", "/api/v1/departments/{id}")
                            .contains(a.path()))
            .map(a -> a.id())
            .collect(java.util.stream.Collectors.toSet());
    grants.save(role, roleStore.revision(), menus.revision(), Set.of(), Set.of(), apiIds, "授权部门查询");
    var rules =
        Set.of(new DataScopeRule(ResourceType.DEPARTMENT, ScopeKind.DEPARTMENT, root.id(), true));
    assertThat(scopes.preview(role, ResourceType.DEPARTMENT, rules, null, 1, 1).total())
        .isEqualTo(2);
    scopes.save(role, roleStore.revision(), rules, "限定部门子树");
    assignments.replace(principal.id(), Set.of(role), roleStore.revision(), "配置部门测试角色");
    var client = login(principal);
    assertThat(client.data(client.getPath("/api/v1/departments")).get("total").asInt())
        .isEqualTo(2);
    assertThat(client.getPath("/api/v1/departments/" + sibling.id()).getResponse().getStatus())
        .isEqualTo(404);
    RbacFunctionTest.bootstrap();
    departments.move(child.id(), child.version(), sibling.id());
    assertThat(client.getPath("/api/v1/departments/" + child.id()).getResponse().getStatus())
        .isEqualTo(404);
  }

  private cn.aiplatform.organization.internal.domain.model.DepartmentFields departmentFields() {
    String code = unique();
    return new cn.aiplatform.organization.internal.domain.model.DepartmentFields(
        code, code, null, null, null, 0);
  }

  RbacTestClient login(UserAccount account) throws Exception {
    var admin = new RbacTestClient(mvc, json);
    assertThat(
            admin
                .login("BOOTSTRAP", "f05admin", "F05.integration.password!")
                .getResponse()
                .getStatus())
        .isEqualTo(200);
    var ticket =
        admin.data(
            admin.write(
                "POST",
                "/api/v1/users/" + account.id() + "/password-tickets",
                Map.of("version", 0, "purpose", "INITIAL_PASSWORD", "reason", "设置范围测试凭据"),
                null));
    var token = new java.net.URI(ticket.get("setupUrl").asText()).getFragment().split("token=")[1];
    var client = new RbacTestClient(mvc, json);
    String password = "F05.user.password.2026!";
    assertThat(
            client
                .write(
                    "POST",
                    "/api/v1/auth/password-tickets/consume",
                    Map.of("token", token, "newPassword", password, "confirmPassword", password),
                    null)
                .getResponse()
                .getStatus())
        .isEqualTo(204);
    assertThat(client.login("USER", account.username(), password).getResponse().getStatus())
        .isEqualTo(200);
    return client;
  }

  String unique() {
    return "f05" + java.util.UUID.randomUUID().toString().replace("-", "");
  }
}
