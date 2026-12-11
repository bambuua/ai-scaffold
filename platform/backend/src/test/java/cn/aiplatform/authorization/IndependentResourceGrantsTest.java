package cn.aiplatform.authorization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cn.aiplatform.authorization.internal.menu.application.MenuInput;
import cn.aiplatform.authorization.internal.menu.application.MenuService;
import cn.aiplatform.authorization.internal.menu.domain.MenuStatus;
import cn.aiplatform.authorization.internal.menu.domain.MenuType;
import cn.aiplatform.authorization.internal.rbac.application.RoleCommands;
import cn.aiplatform.authorization.internal.rbac.application.RoleStore;
import cn.aiplatform.authorization.internal.rbac.application.UserRoleCommands;
import cn.aiplatform.authorization.internal.resource.application.ResourceGrants;
import cn.aiplatform.authorization.internal.resource.application.ResourceStore;
import cn.aiplatform.authorization.internal.resource.domain.ApiResource;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.security.ActorIdentity;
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

/** 独立MySQL库验证三个授权集合，不连接或清理用户预览库。 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "F04_MYSQL_TEST", matches = "true")
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:mysql://127.0.0.1:43316/f04_v3_function_test?connectionTimeZone=UTC",
      "spring.datasource.username=root",
      "spring.datasource.password=f01_local_test",
      "platform.bootstrap.username=f04admin",
      "platform.bootstrap.password=F04.integration.password!",
      "platform.security.session.store=DB"
    })
class IndependentResourceGrantsTest {
  /** 新版独立授权用例。 */
  @Autowired ResourceGrants grants;

  /** 精确接口关系权威。 */
  @Autowired ResourceStore resources;

  /** 角色资料写用例。 */
  @Autowired RoleCommands roles;

  /** 角色版本与关系。 */
  @Autowired RoleStore store;

  /** 菜单业务用例。 */
  @Autowired MenuService menus;

  /** 明确用户角色关系。 */
  @Autowired UserRoleCommands assignments;

  /** 用户业务用例。 */
  @Autowired cn.aiplatform.user.internal.application.UserCommands users;

  /** 机构业务用例。 */
  @Autowired
  cn.aiplatform.organization.internal.application.command.InstitutionCommands institutions;

  /** 实际数据源隔离保护。 */
  @Autowired javax.sql.DataSource dataSource;

  /** 真实安全链验证。 */
  @Autowired MockMvc mvc;

  /** 与生产一致的JSON转换。 */
  @Autowired ObjectMapper json;

  @BeforeEach
  void isolate() throws Exception {
    try (var c = dataSource.getConnection()) {
      assertThat(c.getCatalog()).isIn("f04_v3_function_test", "f04_v3_redis_function_test");
    }
    RbacFunctionTest.bootstrap();
  }

  @AfterEach
  void clear() {
    org.springframework.security.core.context.SecurityContextHolder.clearContext();
  }

  private String unique() {
    return "v3" + java.util.UUID.randomUUID().toString().replace("-", "");
  }

  private String role() {
    return roles.create(unique(), "独立授权功能验证", null, 0).id();
  }

  private String page() {
    return menus.all().stream()
        .filter(n -> "roles".equals(n.pageKey()))
        .findFirst()
        .orElseThrow()
        .id();
  }

  private ApiResource api(String path) {
    return grants.activeApis().stream()
        .filter(a -> a.method().equals("GET") && a.path().equals(path))
        .findFirst()
        .orElseThrow();
  }

  private long save(String role, Set<String> nodes, Set<String> buttons, Set<String> apis) {
    return grants.save(role, store.revision(), menus.revision(), nodes, buttons, apis, "功能验证独立集合");
  }

  private cn.aiplatform.authorization.internal.menu.domain.MenuNode button() {
    return menus.create(
        new MenuInput(
            null,
            "页面配置按钮",
            MenuType.BUTTON,
            page(),
            null,
            unique(),
            null,
            0,
            MenuStatus.ENABLED,
            false,
            "尚未接入控件"));
  }

  @Test
  void menuButtonAndApiCanEachBeGrantedWithoutTheOtherTwo() {
    String r = role();
    var b = button();
    save(r, Set.of(page()), Set.of(), Set.of());
    assertThat(store.menuIds(r)).containsExactly(page());
    assertThat(resources.roleApis(r)).isEmpty();
    assertThat(store.permissionCodes(r)).isEmpty();
    save(r, Set.of(), Set.of(b.id()), Set.of());
    assertThat(store.menuIds(r)).containsExactly(b.id());
    assertThat(resources.roleApis(r)).isEmpty();
    var a = api("/api/v1/roles");
    save(r, Set.of(), Set.of(), Set.of(a.id()));
    assertThat(store.menuIds(r)).isEmpty();
    assertThat(resources.roleApis(r)).containsExactly(a.id());
    assertThat(store.permissionCodes(r)).containsExactly(a.permissionCode());
  }

  @Test
  void associationDoesNotChangeExistingRoleAndDeselectDoesNotRevokeApi() {
    String r = role();
    var b = button();
    var a = api("/api/v1/roles");
    save(r, Set.of(page()), Set.of(b.id()), Set.of(a.id()));
    grants.bind(b.id(), menus.revision(), Set.of(a.id()), "关联建议接口");
    grants.bind(b.id(), menus.revision(), Set.of(), "移除建议接口");
    assertThat(resources.roleApis(r)).containsExactly(a.id());
    save(r, Set.of(), Set.of(), Set.of(a.id()));
    assertThat(resources.roleApis(r)).containsExactly(a.id());
    assertThat(store.menuIds(r)).isEmpty();
  }

  @Test
  void laterRegistrationDoesNotRegrantRevokedApi() {
    String r = role();
    var a = api("/api/v1/roles");
    save(r, Set.of(), Set.of(), Set.of(a.id()));
    save(r, Set.of(), Set.of(), Set.of());
    grants.register();
    grants.register();
    assertThat(resources.roleApis(r)).isEmpty();
  }

  @Test
  void staleRevisionAndUnknownIdsLeaveAllCollectionsUntouched() {
    String r = role();
    long before = store.revision();
    var a = api("/api/v1/roles");
    save(r, Set.of(), Set.of(), Set.of(a.id()));
    assertThatThrownBy(
            () -> grants.save(r, before, menus.revision(), Set.of(), Set.of(), Set.of(), "过期授权版本"))
        .isInstanceOf(BusinessException.class);
    long current = store.revision();
    assertThatThrownBy(() -> save(r, Set.of(), Set.of(), Set.of(a.id(), "not-existing")))
        .isInstanceOf(BusinessException.class);
    assertThat(resources.roleApis(r)).containsExactly(a.id());
    assertThat(store.revision()).isEqualTo(current);
  }

  @Test
  void unknownButtonsAreMaintainableButNeverGenerateApiGrants() {
    var b = button();
    assertThat(b.permissionCode()).isNull();
    assertThat(resources.menuApis(b.id())).isEmpty();
    String r = role();
    save(r, Set.of(), Set.of(b.id()), Set.of());
    assertThat(store.permissionCodes(r)).isEmpty();
  }

  @Test
  void roleGovernanceApiCanBeGrantedButRetiredBuiltinCannotBeEdited() {
    String r = role();
    var protectedApi =
        grants.activeApis().stream()
            .filter(a -> a.permissionCode().equals("rbac.role.permissions"))
            .findFirst()
            .orElseThrow();
    save(r, Set.of(), Set.of(), Set.of(protectedApi.id()));
    assertThat(resources.roleApis(r)).containsExactly(protectedApi.id());
    assertThatThrownBy(() -> save(UserRoleCommands.ADMIN_ROLE, Set.of(), Set.of(), Set.of()))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void twoEndpointsSharingTheSameActionRemainIndependentlyAuthorized() {
    String r = role();
    String code = unique();
    var institution =
        institutions.create(
            null,
            new cn.aiplatform.organization.internal.domain.model.InstitutionFields(
                code, "验证机构" + code, "BRANCH", null, null, null, null, null, 0));
    String userId =
        users
            .create(
                code,
                institution.id(),
                null,
                new cn.aiplatform.user.internal.domain.UserProfile("验证用户", null, null, null, null))
            .id();
    var a = api("/api/v1/roles");
    var other = api("/api/v1/roles/{id}");
    assignments.replace(userId, Set.of(r), store.revision(), "独立授权验证");
    save(r, Set.of(), Set.of(), Set.of(a.id()));
    var subject = new ActorIdentity.Subject("USER", userId);
    assertThat(grants.allowed(subject, a.method(), a.path())).isTrue();
    assertThat(grants.allowed(subject, other.method(), other.path())).isFalse();
  }

  @Test
  void menuAndInterfaceRelationUseIndependentVersion() {
    String r = role();
    var b = button();
    long version = menus.revision();
    long auth = store.revision();
    var a = api("/api/v1/roles");
    grants.bind(b.id(), version, Set.of(a.id()), "更新按钮接口建议");
    assertThat(store.revision()).isEqualTo(auth);
    assertThatThrownBy(
            () -> grants.save(r, auth, version, Set.of(), Set.of(), Set.of(), "使用过时菜单草稿"))
        .isInstanceOf(BusinessException.class);
  }
}
