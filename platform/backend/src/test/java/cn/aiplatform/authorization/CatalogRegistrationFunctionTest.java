package cn.aiplatform.authorization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.reset;

import cn.aiplatform.authorization.contract.PermissionCatalog;
import cn.aiplatform.authorization.contract.PermissionDefinition;
import cn.aiplatform.authorization.internal.catalog.application.FunctionalCatalog;
import cn.aiplatform.authorization.internal.menu.application.MenuCatalog;
import cn.aiplatform.authorization.internal.menu.application.MenuRegistration;
import cn.aiplatform.authorization.internal.menu.application.MenuService;
import cn.aiplatform.authorization.internal.menu.application.MenuStore;
import cn.aiplatform.authorization.internal.rbac.application.RoleStore;
import cn.aiplatform.shared.error.BusinessException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.ObjectMapper;

/** 自动登记的独立MySQL验证，固定专用库；绝不修改用户预览。 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "F04_MYSQL_TEST", matches = "true")
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:mysql://127.0.0.1:43316/f04_v2_function_test?connectionTimeZone=UTC",
      "spring.datasource.username=root",
      "spring.datasource.password=f01_local_test",
      "platform.bootstrap.username=f04v2admin",
      "platform.bootstrap.password=F04.integration.password!",
      "platform.security.session.store=DB"
    })
class CatalogRegistrationFunctionTest {
  @Autowired FunctionalCatalog catalog;
  @Autowired MenuRegistration registration;
  @Autowired MenuService menus;
  @Autowired MenuStore store;
  @Autowired RoleStore roles;
  @Autowired PermissionCatalog permissions;
  @Autowired ObjectMapper json;
  @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
  @Autowired javax.sql.DataSource dataSource;
  @MockitoSpyBean MenuCatalog pageCatalog;
  String fixturePage;

  @BeforeEach
  void protect() throws Exception {
    try (var c = dataSource.getConnection()) {
      assertThat(c.getCatalog()).isEqualTo("f04_v2_function_test");
    }
    RbacFunctionTest.bootstrap();
  }

  @AfterEach
  void cleanup() {
    // 只退役本方法新建的测试页面，永久代码保留；没有清库和跨库写入。
    if (fixturePage != null) {
      jdbc.update(
          "UPDATE sys_menu_node SET deleted_at=UTC_TIMESTAMP(6) WHERE page_key=? OR parent_id IN (SELECT id FROM (SELECT id FROM sys_menu_node WHERE page_key=?) x)",
          fixturePage,
          fixturePage);
    }
    reset(pageCatalog);
    org.springframework.security.core.context.SecurityContextHolder.clearContext();
  }

  @Test
  void scannedOriginalRoutesAndPermissionDefinitionsRemainExactlyEquivalent() throws Exception {
    java.nio.file.Files.writeString(
        java.nio.file.Path.of("../../.codex-local/f04v2-permissions.generated.json"),
        json.writeValueAsString(
            new PermissionCatalog.Manifest(
                permissions.version(),
                permissions.permissions().values().stream()
                    .sorted(java.util.Comparator.comparing(PermissionDefinition::code))
                    .toList(),
                permissions.bindings())));
    // V1 快照保留历史授予字段，等价性检查只比较现行接口契约。
    var oldTree =
        json.readTree(getClass().getResourceAsStream("/authorization/v1-permissions.json"));
    for (var point : oldTree.get("permissions"))
      ((tools.jackson.databind.node.ObjectNode) point).remove("grantMode");
    var old = json.treeToValue(oldTree, PermissionCatalog.Manifest.class);
    assertThat(permissions.permissions().values())
        .usingRecursiveFieldByFieldElementComparatorIgnoringFields("name")
        .containsExactlyInAnyOrderElementsOf(old.permissions());
    var routes =
        permissions.bindings().stream()
            .collect(java.util.stream.Collectors.toMap(b -> b.method() + " " + b.path(), b -> b));
    for (var b : old.bindings()) {
      var actual = routes.get(b.method() + " " + b.path());
      assertThat(actual).isNotNull();
      assertThat(actual.kind()).isEqualTo(b.kind());
      assertThat(actual.permissionCode()).isEqualTo(b.permissionCode());
    }
    assertThat(permissions.bindings().size()).isGreaterThan(old.bindings().size());
  }

  @Test
  void publishedPageBecomesCandidateMountsWithButtonsButGrantsNobody() {
    var p = newPage();
    long roleMenus = jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_menu", Long.class);
    assertThat(catalog.functions(null, p.name(), "UNMOUNTED", 1, 20).total()).isEqualTo(1);
    var page =
        registration.mount(
            p.pageKey(), null, p.name(), "Folder", 10, false, "明确挂载测试页面", catalog.revision());
    var buttons = store.all().stream().filter(n -> page.id().equals(n.parentId())).toList();
    assertThat(buttons).hasSize(1);
    assertThat(buttons.getFirst().permissionCode()).isEqualTo("rbac.role.read");
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_menu", Long.class))
        .isEqualTo(roleMenus);
    assertThat(catalog.functions(null, p.name(), "MOUNTED", 1, 20).total()).isEqualTo(1);
    assertThat(catalog.references(page.id(), 1, 20).total()).isZero();
    assertThatThrownBy(
            () ->
                registration.mount(
                    p.pageKey(), null, p.name(), null, 0, false, "重复挂载应拒绝", catalog.revision()))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void registrationIsIdempotentAndPreservesHiddenStateAndVersions() {
    var p = newPage();
    var page =
        registration.mount(
            p.pageKey(), null, p.name(), null, 0, false, "幂等补齐验证", catalog.revision());
    var button =
        store.all().stream().filter(n -> page.id().equals(n.parentId())).findFirst().orElseThrow();
    menus.update(
        button.id(), button.version(), button.name(), null, button.sortOrder(), true, "人工隐藏应保留");
    var before = store.find(button.id());
    long revision = store.revision(), auth = roles.revision();
    registration.synchronize();
    assertThat(store.find(button.id())).isEqualTo(before);
    assertThat(store.revision()).isEqualTo(revision);
    assertThat(roles.revision()).isEqualTo(auth);
  }

  @Test
  void staleCatalogCannotWriteAndLayoutPaginationExcludesButtonsInDatabase() {
    catalog.checkFrontend(pageCatalog.digest());
    assertThatThrownBy(() -> catalog.checkFrontend("0".repeat(64)))
        .isInstanceOf(BusinessException.class);
    var p = newPage();
    var before = store.revision();
    assertThatThrownBy(
            () ->
                registration.mount(
                    p.pageKey(), null, p.name(), null, 0, false, "旧目录拒绝", "0".repeat(64)))
        .isInstanceOf(BusinessException.class);
    assertThat(store.revision()).isEqualTo(before);
    var total =
        store.all().stream()
            .filter(
                n -> n.type() != cn.aiplatform.authorization.internal.menu.domain.MenuType.BUTTON)
            .count();
    var result = menus.page(new MenuStore.Filter(null, true, null, null, null, 1, 2, true));
    assertThat(result.total()).isEqualTo(total);
    assertThat(result.items()).hasSize(2);
    assertThat(result.items())
        .noneMatch(
            n -> n.type() == cn.aiplatform.authorization.internal.menu.domain.MenuType.BUTTON);
  }

  @Test
  void presentationRequiresPageVersionAndNeverMutatesRoleGrants() {
    var p = newPage();
    var page =
        registration.mount(
            p.pageKey(), null, p.name(), null, 0, false, "展示版本验证", catalog.revision());
    long auth = roles.revision();
    registration.presentation(
        page.id(), page.version(), p.actions().getFirst().actionKey(), true, "隐藏但不撤权");
    assertThat(roles.revision()).isEqualTo(auth);
    assertThatThrownBy(
            () ->
                registration.presentation(
                    page.id(), page.version(), p.actions().getFirst().actionKey(), false, "旧版本拒绝"))
        .isInstanceOf(BusinessException.class);
  }

  private MenuCatalog.PageSpec newPage() {
    fixturePage = "v2fixture" + java.util.UUID.randomUUID().toString().replace("-", "");
    var page =
        new MenuCatalog.PageSpec(
            fixturePage,
            "自动发现验证" + fixturePage,
            "#" + fixturePage,
            "rbac.role.read",
            "authorization",
            "独立验证库页面夹具",
            List.of(new MenuCatalog.ActionSpec(fixturePage + ".read", "读取示例", "rbac.role.read")));
    var all = new java.util.ArrayList<>(pageCatalog.pages());
    all.add(page);
    doReturn(List.copyOf(all)).when(pageCatalog).pages();
    return page;
  }
}
