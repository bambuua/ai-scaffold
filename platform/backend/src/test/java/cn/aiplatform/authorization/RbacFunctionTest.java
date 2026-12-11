package cn.aiplatform.authorization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cn.aiplatform.authorization.contract.ActionAuthorization;
import cn.aiplatform.authorization.contract.PermissionCatalog;
import cn.aiplatform.authorization.internal.menu.application.MenuService;
import cn.aiplatform.authorization.internal.rbac.application.RoleCommands;
import cn.aiplatform.authorization.internal.rbac.application.RoleQueries;
import cn.aiplatform.authorization.internal.rbac.application.RoleStore;
import cn.aiplatform.authorization.internal.rbac.application.UserRoleCommands;
import cn.aiplatform.authorization.internal.rbac.domain.RoleStatus;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.security.ActorIdentity;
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

/** RBAC真实MySQL功能验证；使用新增唯一数据，不清理用户预览或其他功能库。 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "F04_MYSQL_TEST", matches = "true")
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:mysql://127.0.0.1:43316/f04_rbac_function_test?connectionTimeZone=UTC",
      "spring.datasource.username=root",
      "spring.datasource.password=f01_local_test",
      "platform.bootstrap.username=f04admin",
      "platform.bootstrap.password=F04.integration.password!",
      "platform.security.session.store=DB"
    })
class RbacFunctionTest {
  @Autowired
  cn.aiplatform.authorization.internal.rbac.application.FunctionalGrants functionalGrants;

  @Test
  void mergedPermissionSourcesRemainUntilLastRoleIsRevoked() {
    var user = user();
    var one = role();
    var two = role();
    grant(one.id(), Set.of("rbac.role.read"));
    grant(two.id(), Set.of("rbac.role.read"));
    assignments.replace(user.id(), Set.of(one.id(), two.id()), store.revision(), "来源合并验证");
    assertThat(store.permissionSources(user.id())).hasSize(2);
    assertThat(functionalGrants.userAccess(user.id()).get("items")).asList().hasSize(1);
    assignments.replace(user.id(), Set.of(two.id()), store.revision(), "撤销一个来源");
    assertThat(store.permissionSources(user.id())).hasSize(1);
    assertThat(actions.allowed(subject(user.id()), "rbac.role.read")).isTrue();
    assignments.replace(user.id(), Set.of(), store.revision(), "撤销最后来源");
    assertThat(store.permissionSources(user.id())).isEmpty();
    assertThat(actions.allowed(subject(user.id()), "rbac.role.read")).isFalse();
  }

  @Test
  void concurrentMenuGrantAndDisableDeleteCannotLeaveDanglingAuthorization() throws Exception {
    var role = role();
    var node =
        menus.create(
            new cn.aiplatform.authorization.internal.menu.application.MenuInput(
                unique(),
                "并发菜单引用",
                cn.aiplatform.authorization.internal.menu.domain.MenuType.DIRECTORY,
                null,
                null,
                null,
                null,
                0,
                cn.aiplatform.authorization.internal.menu.domain.MenuStatus.ENABLED,
                false,
                null));
    long revision = store.revision();
    try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
      var granted =
          pool.submit(
              () -> {
                bootstrap();
                try {
                  roles.permissions(role.id(), revision, Set.of(node.id()), Set.of(), "并发授权");
                  return true;
                } catch (BusinessException rejected) {
                  return false;
                } finally {
                  org.springframework.security.core.context.SecurityContextHolder.clearContext();
                }
              });
      var deleted =
          pool.submit(
              () -> {
                bootstrap();
                try {
                  var n =
                      menus.status(
                          node.id(),
                          node.version(),
                          cn.aiplatform.authorization.internal.menu.domain.MenuStatus.DISABLED,
                          "并发停用");
                  menus.delete(n.id(), n.version(), "并发删除");
                  return true;
                } catch (BusinessException rejected) {
                  return false;
                } finally {
                  org.springframework.security.core.context.SecurityContextHolder.clearContext();
                }
              });
      assertThat(granted.get() && deleted.get()).isFalse();
    }
    for (String id : store.menuIds(role.id())) assertThat(menus.detail(id)).isNotNull();
  }

  @Test
  void concurrentCompleteGrantPutsCannotOverwriteAnUnseenChange() throws Exception {
    var role = role();
    long revision = store.revision();
    try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
      var first = pool.submit(() -> putAtVersion(role.id(), revision, "menu.read"));
      var second = pool.submit(() -> putAtVersion(role.id(), revision, "rbac.role.read"));
      assertThat(java.util.List.of(first.get(), second.get()))
          .containsExactlyInAnyOrder(true, false);
    }
    assertThat(store.permissionCodes(role.id())).hasSize(1);
  }

  private boolean putAtVersion(String id, long revision, String code) {
    bootstrap();
    try {
      roles.permissions(id, revision, Set.of(), Set.of(code), "并发完整集合");
      return true;
    } catch (BusinessException rejected) {
      return false;
    } finally {
      org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }
  }

  @Test
  void directBusinessWriteRetainsStableForbiddenErrorWithoutExpressionWrapping() {
    var target = user();
    ActorIdentity identity = () -> subject(target.id());
    org.springframework.security.core.context.SecurityContextHolder.getContext()
        .setAuthentication(
            org.springframework.security.authentication.UsernamePasswordAuthenticationToken
                .authenticated(identity, "", java.util.List.of()));
    assertThatThrownBy(
            () ->
                users.update(
                    target.id(),
                    target.version(),
                    new cn.aiplatform.user.internal.domain.UserProfile(
                        "越权变更", null, null, null, null)))
        .isInstanceOf(BusinessException.class)
        .satisfies(error -> assertThat(((BusinessException) error).code()).isEqualTo("FORBIDDEN"));
  }

  @Test
  void administrationJsonIsBoundedBeforeParsingLargeCollections() throws Exception {
    var client = admin();
    var response =
        client.write(
            "POST",
            "/api/v1/roles",
            Map.of("code", "oversized.role", "name", "超大请求", "description", "大".repeat(50000)),
            null);
    assertThat(response.getResponse().getStatus()).isEqualTo(413);
    assertThat(response.getResponse().getContentAsString()).contains("FILE_TOO_LARGE");
  }

  @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
  cn.aiplatform.shared.audit.AuditTrail audit;

  @Test
  void referencedMenuCannotBeDeletedUntilRoleRelationshipIsRemoved() {
    var role = role();
    var node =
        menus.create(
            new cn.aiplatform.authorization.internal.menu.application.MenuInput(
                unique(),
                "角色引用目录",
                cn.aiplatform.authorization.internal.menu.domain.MenuType.DIRECTORY,
                null,
                null,
                null,
                null,
                0,
                cn.aiplatform.authorization.internal.menu.domain.MenuStatus.ENABLED,
                false,
                null));
    assertThat(menus.impact(node.id()).get("roleIntegrationReady")).isEqualTo(true);
    roles.permissions(role.id(), store.revision(), Set.of(node.id()), Set.of(), "明确授予目录");
    var disabled =
        menus.status(
            node.id(),
            node.version(),
            cn.aiplatform.authorization.internal.menu.domain.MenuStatus.DISABLED,
            "先停用目录");
    assertThatThrownBy(() -> menus.delete(node.id(), disabled.version(), "引用未解除"))
        .isInstanceOf(BusinessException.class);
    roles.permissions(role.id(), store.revision(), Set.of(), Set.of(), "明确移除失效菜单引用");
    menus.delete(node.id(), disabled.version(), "引用解除可删除");
  }

  @Test
  void auditFailureRollsBackRoleGrantsAndAuthorizationRevision() {
    var role = role();
    long revision = store.revision();
    cn.aiplatform.shared.audit.AuditTrail target =
        org.springframework.test.util.AopTestUtils.getUltimateTargetObject(audit);
    try {
      org.mockito.Mockito.doThrow(new IllegalStateException("注入角色审计失败"))
          .when(target)
          .record(org.mockito.ArgumentMatchers.any());
      assertThatThrownBy(
              () ->
                  roles.permissions(
                      role.id(), revision, Set.of(), Set.of("rbac.role.read"), "必须整体回滚"))
          .isInstanceOf(IllegalStateException.class);
      assertThat(store.permissionCodes(role.id())).isEmpty();
      assertThat(store.revision()).isEqualTo(revision);
    } finally {
      org.mockito.Mockito.reset(target);
    }
  }

  @Test
  void inputBatchLimitsAreCheckedBeforePartialWrites() {
    var role = role();
    long revision = store.revision();
    var tooManyPoints =
        java.util.stream.IntStream.range(0, 501)
            .mapToObj(i -> "point" + i)
            .collect(java.util.stream.Collectors.toSet());
    assertThatThrownBy(
            () -> roles.permissions(role.id(), revision, Set.of(), tooManyPoints, "超过权限上限"))
        .isInstanceOf(BusinessException.class);
    var tooManyUsers =
        java.util.stream.IntStream.range(0, 101)
            .mapToObj(i -> "user" + i)
            .collect(java.util.stream.Collectors.toSet());
    assertThatThrownBy(
            () -> assignments.members(role.id(), tooManyUsers, Set.of(), revision, "超过成员批次上限"))
        .isInstanceOf(BusinessException.class);
    assertThat(store.revision()).isEqualTo(revision);
  }

  @Autowired RoleCommands roles;
  @Autowired RoleQueries queries;
  @Autowired UserRoleCommands assignments;
  @Autowired RoleStore store;
  @Autowired ActionAuthorization actions;
  @Autowired PermissionCatalog catalog;
  @Autowired MenuService menus;

  @Autowired
  cn.aiplatform.organization.internal.application.command.InstitutionCommands institutions;

  @Autowired cn.aiplatform.user.internal.application.UserCommands users;
  @Autowired javax.sql.DataSource dataSource;
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;

  @BeforeEach
  void isolate() throws Exception {
    try (var c = dataSource.getConnection()) {
      assertThat(c.getCatalog()).isIn("f04_rbac_function_test", "f04_rbac_redis_function_test");
    }
    bootstrap();
  }

  @AfterEach
  void cleanupContext() {
    org.springframework.security.core.context.SecurityContextHolder.clearContext();
  }

  static void bootstrap() {
    ActorIdentity identity = () -> new ActorIdentity.Subject("BOOTSTRAP", null);
    org.springframework.security.core.context.SecurityContextHolder.getContext()
        .setAuthentication(
            org.springframework.security.authentication.UsernamePasswordAuthenticationToken
                .authenticated(
                    identity,
                    "",
                    java.util.List.of(
                        new org.springframework.security.core.authority.SimpleGrantedAuthority(
                            "ORG_ADMIN"))));
  }

  private String unique() {
    return "r" + java.util.UUID.randomUUID().toString().replace("-", "");
  }

  private cn.aiplatform.authorization.internal.rbac.domain.Role role() {
    return roles.create(unique(), "功能角色", null, 0);
  }

  private cn.aiplatform.user.internal.domain.UserAccount user() {
    bootstrap();
    String code = unique();
    var i =
        institutions.create(
            null,
            new cn.aiplatform.organization.internal.domain.model.InstitutionFields(
                code, "权限机构" + code, "BRANCH", null, null, null, null, null, 0));
    return users.create(
        code,
        i.id(),
        null,
        new cn.aiplatform.user.internal.domain.UserProfile("权限用户", null, null, null, null));
  }

  private RbacTestClient admin() throws Exception {
    var c = new RbacTestClient(mvc, json);
    assertThat(
            c.login("BOOTSTRAP", "f04admin", "F04.integration.password!").getResponse().getStatus())
        .isEqualTo(200);
    return c;
  }

  private void grant(String id, Set<String> points) {
    bootstrap();
    roles.permissions(id, store.revision(), Set.of(), points, "功能验证明确授权");
  }

  private ActorIdentity.Subject subject(String id) {
    return new ActorIdentity.Subject("USER", id);
  }

  @Test
  void newRoleIsEmptyAndPermanentCodeIsNotReused() {
    var r = role();
    assertThat(queries.permissions(r.id()).permissionCodes()).isEmpty();
    assertThat(queries.permissions(r.id()).menuIds()).isEmpty();
    r = roles.status(r.id(), r.version(), RoleStatus.DISABLED, "删除前先停用");
    roles.delete(r.id(), r.version(), "验证编码保留");
    String code = r.code();
    assertThatThrownBy(() -> roles.create(code, "重复", null, 0))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void invalidInputsAndUnknownOrWildcardPermissionsCannotBeGranted() {
    var r = role();
    assertThatThrownBy(() -> roles.create("*", "非法", null, 0))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(
            () -> roles.permissions(r.id(), store.revision(), Set.of(), Set.of("*:*:*"), "不得通配授权"))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(
            () ->
                roles.permissions(
                    r.id(), store.revision(), Set.of(), Set.of("auth.session.force"), "普通角色不得强退"))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> grant(r.id(), Set.of("user.create")))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void menuGrantNeedsReadAndButtonOwnerAndDoesNotGrantSiblings() {
    var r = role();
    var page =
        menus.all().stream().filter(n -> "users".equals(n.pageKey())).findFirst().orElseThrow();
    var button =
        menus.all().stream()
            .filter(n -> "user.create".equals(n.actionKey()))
            .findFirst()
            .orElseThrow();
    assertThatThrownBy(
            () -> roles.permissions(r.id(), store.revision(), Set.of(page.id()), Set.of(), "缺读取动作"))
        .isInstanceOf(BusinessException.class);
    // V2按钮展示可独立于导航关联，但仍必须明确具备所属页面读取权。
    roles.permissions(
        r.id(),
        store.revision(),
        Set.of(button.id()),
        Set.of("user.read", "user.create"),
        "操作展示独立导航");
    assertThat(queries.permissions(r.id()).menuIds()).containsExactly(button.id());
    roles.permissions(
        r.id(),
        store.revision(),
        Set.of(page.id(), button.id()),
        Set.of("user.read", "user.create"),
        "明确页面按钮及动作");
    assertThat(queries.permissions(r.id()).menuIds())
        .containsExactlyInAnyOrder(page.id(), button.id());
  }

  @Test
  void roleUnionRevocationAndDisableUseLatestCommittedAuthority() {
    var user = user();
    var first = role();
    var second = role();
    grant(first.id(), Set.of("rbac.role.read"));
    grant(second.id(), Set.of("rbac.role.read"));
    assignments.replace(user.id(), Set.of(first.id(), second.id()), store.revision(), "双角色相同读取点");
    assertThat(actions.allowed(subject(user.id()), "rbac.role.read")).isTrue();
    assignments.replace(user.id(), Set.of(second.id()), store.revision(), "撤销一个来源");
    assertThat(actions.allowed(subject(user.id()), "rbac.role.read")).isTrue();
    roles.status(second.id(), second.version(), RoleStatus.DISABLED, "停用剩余来源");
    assertThat(actions.allowed(subject(user.id()), "rbac.role.read")).isFalse();
  }

  @Test
  void customScopedPermissionsDoNotDefaultToAllResources() {
    var user = user();
    var role = role();
    grant(role.id(), Set.of("user.read"));
    assignments.replace(user.id(), Set.of(role.id()), store.revision(), "仅配置动作未配置范围");
    assertThat(actions.permissions(subject(user.id()))).contains("user.read");
    assertThat(actions.allowed(subject(user.id()), "user.read")).isFalse();
    assertThat(actions.denial(subject(user.id()), "user.read").code())
        .isEqualTo("RESOURCE_SCOPE_NOT_READY");
  }

  @Test
  void retiredAdministratorCannotBeGrantedOrDelegate() {
    var user = user();
    assertThatThrownBy(
            () ->
                assignments.replace(
                    user.id(), Set.of(UserRoleCommands.ADMIN_ROLE), store.revision(), "尝试授予退役角色"))
        .isInstanceOf(BusinessException.class);
    assertThat(actions.allowed(subject(user.id()), "user.read")).isFalse();
    ActorIdentity identity = () -> subject(user.id());
    org.springframework.security.core.context.SecurityContextHolder.getContext()
        .setAuthentication(
            org.springframework.security.authentication.UsernamePasswordAuthenticationToken
                .authenticated(identity, "", java.util.List.of()));
    assertThatThrownBy(() -> roles.create(unique(), "不得转授", null, 0))
        .isInstanceOf(BusinessException.class);
    bootstrap();
    assertThat(actions.allowed(subject(user.id()), "user.read")).isFalse();
  }

  @Test
  void staleCollectionDoesNotOverwriteAndIdenticalPutIsNoOp() {
    var role = role();
    long original = store.revision();
    long changed =
        roles.permissions(role.id(), original, Set.of(), Set.of("rbac.role.read"), "明确授权");
    assertThat(changed).isGreaterThan(original);
    assertThat(roles.permissions(role.id(), changed, Set.of(), Set.of("rbac.role.read"), "无差异重试"))
        .isEqualTo(changed);
    assertThatThrownBy(() -> roles.permissions(role.id(), original, Set.of(), Set.of(), "过时提交"))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void inactiveUserAndInvalidMemberBatchRollBackCompletely() {
    var first = user();
    var second = user();
    var role = role();
    users.state(
        second.id(),
        second.version(),
        cn.aiplatform.user.internal.domain.UserStatus.DISABLED,
        "停用不得授予",
        null);
    long version = store.revision();
    assertThatThrownBy(
            () ->
                assignments.members(
                    role.id(), Set.of(first.id(), second.id()), Set.of(), version, "整批原子验证"))
        .isInstanceOf(BusinessException.class);
    assertThat(store.userRoles(first.id())).isEmpty();
    assertThat(store.revision()).isEqualTo(version);
  }

  @Test
  void assignedRoleCannotBeDeletedAndBuiltinCannotBeEdited() {
    var user = user();
    var role = role();
    assignments.replace(user.id(), Set.of(role.id()), store.revision(), "验证角色引用");
    var stopped = roles.status(role.id(), role.version(), RoleStatus.DISABLED, "删除前停用");
    assertThatThrownBy(() -> roles.delete(role.id(), stopped.version(), "仍有成员"))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> queries.detail(UserRoleCommands.ADMIN_ROLE))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> roles.update(UserRoleCommands.ADMIN_ROLE, 1, "篡改", null, 0))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void databaseMemberPaginationAndExactUsernameRemainConsistent() {
    var user = user();
    var role = role();
    assignments.replace(user.id(), Set.of(role.id()), store.revision(), "成员页验证");
    var page = queries.members(role.id(), user.username(), 1, 20);
    assertThat(page.page().total()).isEqualTo(1);
    assertThat(page.page().items().getFirst().profile().username()).isEqualTo(user.username());
    assertThat(queries.members(role.id(), "not_present", 1, 20).page().total()).isZero();
  }

  @Test
  void unknownApiAndOrdinaryUserRoleWritesAreDeniedOverRealSession() throws Exception {
    var ordinary = user();
    var admin = admin();
    String password = "F04.user.password.2026!";
    var ticket =
        admin.data(
            admin.write(
                "POST",
                "/api/v1/users/" + ordinary.id() + "/password-tickets",
                Map.of("version", 0, "purpose", "INITIAL_PASSWORD", "reason", "设置功能验证密码"),
                null));
    String raw = new java.net.URI(ticket.get("setupUrl").asText()).getFragment().split("token=")[1];
    var anonymous = new RbacTestClient(mvc, json);
    assertThat(
            anonymous
                .write(
                    "POST",
                    "/api/v1/auth/password-tickets/consume",
                    Map.of("token", raw, "newPassword", password, "confirmPassword", password),
                    null)
                .getResponse()
                .getStatus())
        .isEqualTo(204);
    var user = new RbacTestClient(mvc, json);
    assertThat(user.login("USER", ordinary.username(), password).getResponse().getStatus())
        .isEqualTo(200);
    assertThat(user.getPath("/api/v1/roles").getResponse().getStatus()).isEqualTo(403);
    assertThat(
            user.write("POST", "/api/v1/roles", Map.of("code", "evil.role", "name", "非法"), null)
                .getResponse()
                .getStatus())
        .isEqualTo(403);
    assertThat(admin.getPath("/api/v1/does-not-exist").getResponse().getStatus()).isEqualTo(403);
  }

  @Test
  void freshSessionReadsBothDeviceRevocationWithoutLogout() throws Exception {
    var ordinary = user();
    var r = role();
    grant(r.id(), Set.of("rbac.role.read"));
    assignments.replace(ordinary.id(), Set.of(r.id()), store.revision(), "双设备撤权验证");
    var admin = admin();
    String password = "F04.devices.password.2026!";
    var ticket =
        admin.data(
            admin.write(
                "POST",
                "/api/v1/users/" + ordinary.id() + "/password-tickets",
                Map.of("version", 0, "purpose", "INITIAL_PASSWORD", "reason", "功能验证设备"),
                null));
    String raw = new java.net.URI(ticket.get("setupUrl").asText()).getFragment().split("token=")[1];
    var anonymous = new RbacTestClient(mvc, json);
    assertThat(
            anonymous
                .write(
                    "POST",
                    "/api/v1/auth/password-tickets/consume",
                    Map.of("token", raw, "newPassword", password, "confirmPassword", password),
                    null)
                .getResponse()
                .getStatus())
        .isEqualTo(204);
    var first = new RbacTestClient(mvc, json);
    var second = new RbacTestClient(mvc, json);
    first.login("USER", ordinary.username(), password);
    second.login("USER", ordinary.username(), password);
    assertThat(first.getPath("/api/v1/roles").getResponse().getStatus()).isEqualTo(200);
    assertThat(second.getPath("/api/v1/roles").getResponse().getStatus()).isEqualTo(200);
    bootstrap();
    assignments.replace(ordinary.id(), Set.of(), store.revision(), "撤销角色但不退出会话");
    assertThat(first.getPath("/api/v1/roles").getResponse().getStatus()).isEqualTo(403);
    assertThat(second.getPath("/api/v1/roles").getResponse().getStatus()).isEqualTo(403);
    assertThat(first.data(first.getPath("/api/v1/session")).get("authenticated").asBoolean())
        .isTrue();
  }
}
