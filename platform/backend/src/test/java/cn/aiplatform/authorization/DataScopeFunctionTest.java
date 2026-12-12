package cn.aiplatform.authorization;

import static org.assertj.core.api.Assertions.assertThat;

import cn.aiplatform.authorization.contract.ResourceDefinition;
import cn.aiplatform.authorization.internal.grant.application.GrantStore;
import cn.aiplatform.authorization.internal.grant.application.InstanceGrants;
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
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.web.PageResult;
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
  @Autowired InstanceGrants instances;
  @Autowired MockMvc mvc;

  /** 仅供隔离库验证，生产环境不存在该资源。 */
  @org.springframework.boot.test.context.TestConfiguration
  static class ObjectFixture {
    @org.springframework.context.annotation.Bean
    ResourceDefinition testResource() {
      return new ResourceDefinition() {
        @Override
        public String code() {
          return "TEST_ASSET";
        }

        @Override
        public String name() {
          return "隔离资产";
        }

        @Override
        public Map<String, String> actions() {
          return Map.of("VIEW", "查看", "USE", "使用");
        }

        @Override
        public PageResult<Option> candidates(String keyword, int pageNum, int pageSize) {
          return new PageResult<>(java.util.List.of(), 0, pageNum, pageSize);
        }

        @Override
        public void requireManagement(String id, Set<String> changes) {
          if (id.equals("blocked"))
            throw new BusinessException(cn.aiplatform.shared.error.CommonCode.FORBIDDEN, "该对象受保护");
        }

        @Override
        public Map<String, String> grantNames(String roleId, Set<String> ids) {
          return ids.stream().collect(java.util.stream.Collectors.toMap(i -> i, i -> "隔离资产"));
        }
      };
    }
  }

  @Test
  void objectGrantRequiresSameRoleAndRevokesImmediately() {
    var principal = createUser();
    String a = roles.create(unique(), "接口角色", null, 0).id();
    String b = roles.create(unique(), "对象角色", null, 0).id();
    String path = "/api/v1/users";
    var apis =
        grants.activeApis().stream()
            .filter(api -> api.path().equals(path) && api.method().equals("GET"))
            .map(api -> api.id())
            .collect(java.util.stream.Collectors.toSet());
    grants.save(a, roleStore.revision(), menus.revision(), Set.of(), Set.of(), apis, "授权精确接口");
    assignments.replace(principal.id(), Set.of(a, b), roleStore.revision(), "分配两个角色");
    var target = new GrantStore.Target("TEST_ASSET", unique(), GrantStore.SubjectType.ROLE, b);
    long old = roleStore.revision();
    long current = instances.save(target, Set.of("VIEW", "USE"), old, "授予对象角色");
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> instances.save(target, Set.of(), old, "过期撤销"))
        .isInstanceOf(BusinessException.class);
    assertThat(
            instances
                .read(new GrantStore.Filter("TEST_ASSET", b, null, 1, 20))
                .page()
                .items()
                .getFirst()
                .name())
        .isEqualTo("隔离资产");
    assertThat(
            instances
                .read(new GrantStore.Filter("TEST_ASSET", null, target.resourceId(), 1, 20))
                .page()
                .total())
        .isEqualTo(1);
    asUser(principal.id());
    assertThat(instances.sources(target.type(), target.resourceId(), "VIEW", "GET", path))
        .isEmpty();
    RbacFunctionTest.bootstrap();
    var direct =
        new GrantStore.Target(
            target.type(), target.resourceId(), GrantStore.SubjectType.USER, principal.id());
    current = instances.save(direct, Set.of("VIEW"), current, "单独查看授权");
    asUser(principal.id());
    assertThat(instances.sources(target.type(), target.resourceId(), "VIEW", "GET", path))
        .containsExactly("USER");
    assertThat(instances.sources(target.type(), target.resourceId(), "USE", "GET", path)).isEmpty();
    assertThat(instances.sources(target.type(), target.resourceId(), "VIEW", "POST", path))
        .isEmpty();
    RbacFunctionTest.bootstrap();
    current = instances.save(direct, Set.of(), current, "撤销直接授权");
    var same =
        new GrantStore.Target(target.type(), target.resourceId(), GrantStore.SubjectType.ROLE, a);
    current = instances.save(same, Set.of("VIEW"), current, "授予接口角色");
    asUser(principal.id());
    assertThat(instances.sources(target.type(), target.resourceId(), "VIEW", "GET", path))
        .containsExactly("ROLE");
    RbacFunctionTest.bootstrap();
    instances.save(same, Set.of(), current, "撤销接口角色授权");
    asUser(principal.id());
    assertThat(instances.sources(target.type(), target.resourceId(), "VIEW", "GET", path))
        .isEmpty();
  }

  @Test
  void directOrganizationGrantAndInvalidChanges() {
    var account = createUser();
    var role = roles.create(unique(), "直属机构测试", null, 0).id();
    var path = "/api/v1/users";
    var ids =
        grants.activeApis().stream()
            .filter(a -> a.method().equals("GET") && a.path().equals(path))
            .map(a -> a.id())
            .collect(java.util.stream.Collectors.toSet());
    grants.save(role, roleStore.revision(), menus.revision(), Set.of(), Set.of(), ids, "授予查询接口");
    assignments.replace(account.id(), Set.of(role), roleStore.revision(), "关联测试角色");
    var institutionGrant =
        new GrantStore.Target(
            "TEST_ASSET", unique(), GrantStore.SubjectType.INSTITUTION, account.institutionId());
    var revision = instances.save(institutionGrant, Set.of("VIEW"), roleStore.revision(), "直属机构查看");
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> instances.save(institutionGrant, Set.of("USE"), revision, "防止新增覆盖", true))
        .isInstanceOf(BusinessException.class);
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> instances.save(institutionGrant, Set.of("INVALID"), revision, "不能越界"))
        .isInstanceOf(BusinessException.class);
    var blocked =
        new GrantStore.Target(
            institutionGrant.type(),
            "blocked",
            institutionGrant.subjectType(),
            institutionGrant.subjectId());
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> instances.save(blocked, Set.of("VIEW"), revision, "业务阻断"))
        .isInstanceOf(BusinessException.class);
    assertThat(roleStore.revision()).isEqualTo(revision);
    asUser(account.id());
    assertThat(
            instances.sources(
                institutionGrant.type(), institutionGrant.resourceId(), "VIEW", "GET", path))
        .containsExactly("INSTITUTION");
    assertThat(
            instances.sources(
                institutionGrant.type(), institutionGrant.resourceId() + "X", "VIEW", "GET", path))
        .isEmpty();
  }

  private void asUser(String id) {
    cn.aiplatform.shared.security.ActorIdentity identity =
        () -> new cn.aiplatform.shared.security.ActorIdentity.Subject("USER", id);
    org.springframework.security.core.context.SecurityContextHolder.getContext()
        .setAuthentication(
            org.springframework.security.authentication.UsernamePasswordAuthenticationToken
                .authenticated(identity, "", java.util.List.of()));
  }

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

  /** 同一用户投影三个资源，整批替换不应突破公共审计容量。 */
  @Test
  void replaceTwoHundredRulesWithoutLosingChanges() {
    String role = roles.create(unique(), "批量范围替换", null, 0).id();
    for (int round = 0; round < 2; round++) {
      var batch = new java.util.HashSet<DataScopeRule>();
      while (batch.size() < 200) {
        var id = createUser().id();
        for (var type : ResourceType.values()) {
          if (batch.size() < 200) batch.add(new DataScopeRule(type, ScopeKind.INSTANCE, id, false));
        }
      }
      scopes.save(role, roleStore.revision(), batch, "批量范围替换");
      assertThat(scopes.read(role).rules()).containsExactlyInAnyOrderElementsOf(batch);
      var page =
          scopes.members(
              role,
              new cn.aiplatform.authorization.internal.scope.application.ScopeStore.MemberFilter(
                  ResourceType.USER,
                  ScopeKind.INSTANCE,
                  false,
                  "范围",
                  null,
                  null,
                  Set.of(),
                  2,
                  20,
                  roleStore.revision()));
      assertThat(page.items()).hasSize(20);
      assertThat(page.total()).isBetween(66L, 67L);
      assertThat(scopes.preview(role, ResourceType.USER, batch, null, 1, 20).total())
          .isEqualTo(page.total());
      assertThat(scopes.preview(role, ResourceType.INSTITUTION, batch, null, 1, 20).total())
          .isBetween(66L, 67L);
      var overflow = new java.util.HashSet<>(batch);
      overflow.add(new DataScopeRule(ResourceType.USER, ScopeKind.SELF, "", false));
      org.assertj.core.api.Assertions.assertThatThrownBy(
              () -> scopes.save(role, roleStore.revision(), overflow, "容量边界验证"))
          .isInstanceOf(BusinessException.class);
      assertThat(scopes.read(role).rules()).containsExactlyInAnyOrderElementsOf(batch);
    }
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

  @Test
  void explicitResourceProjectionPreservesExistingScope() throws Exception {
    var principal = createUser();
    var outside = createUser();
    var department = departments.create(principal.institutionId(), null, departmentFields());
    var otherDepartment = departments.create(outside.institutionId(), null, departmentFields());
    String role = roles.create(unique(), "跨资源范围投影", null, 0).id();
    var apiIds =
        grants.activeApis().stream()
            .filter(
                a ->
                    a.method().equals("GET")
                        && Set.of("/api/v1/users", "/api/v1/institutions").contains(a.path()))
            .map(a -> a.id())
            .collect(java.util.stream.Collectors.toSet());
    grants.save(role, roleStore.revision(), menus.revision(), Set.of(), Set.of(), apiIds, "授权读取接口");
    var userOnly = new DataScopeRule(ResourceType.USER, ScopeKind.SELF, "", false);
    scopes.save(role, roleStore.revision(), Set.of(userOnly), "仅可读取本人");
    assignments.replace(principal.id(), Set.of(role), roleStore.revision(), "配置范围测试角色");
    var client = login(principal);
    assertThat(client.getPath("/api/v1/institutions").getResponse().getStatus()).isEqualTo(403);
    assertThat(client.data(client.getPath("/api/v1/users")).get("total").asInt()).isEqualTo(1);

    RbacFunctionTest.bootstrap();
    var institutionFromSelf =
        new DataScopeRule(ResourceType.INSTITUTION, ScopeKind.SELF, "", false);
    var fromDepartment =
        new DataScopeRule(ResourceType.INSTITUTION, ScopeKind.DEPARTMENT, department.id(), true);
    var fromOtherDepartment =
        new DataScopeRule(
            ResourceType.INSTITUTION, ScopeKind.DEPARTMENT, otherDepartment.id(), false);
    assertThat(
            scopes
                .preview(
                    role,
                    ResourceType.INSTITUTION,
                    Set.of(fromDepartment, fromOtherDepartment),
                    null,
                    1,
                    10)
                .total())
        .isEqualTo(2);
    scopes.save(role, roleStore.revision(), Set.of(userOnly, institutionFromSelf), "明确授权本人机构");
    assertThat(client.data(client.getPath("/api/v1/institutions")).get("total").asInt())
        .isEqualTo(1);
    assertThat(client.data(client.getPath("/api/v1/users")).get("total").asInt()).isEqualTo(1);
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
