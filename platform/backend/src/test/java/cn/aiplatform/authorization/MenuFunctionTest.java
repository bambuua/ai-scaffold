package cn.aiplatform.authorization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

import cn.aiplatform.authorization.internal.menu.application.MenuInput;
import cn.aiplatform.authorization.internal.menu.application.MenuService;
import cn.aiplatform.authorization.internal.menu.application.MenuStore;
import cn.aiplatform.authorization.internal.menu.domain.MenuNode;
import cn.aiplatform.authorization.internal.menu.domain.MenuStatus;
import cn.aiplatform.authorization.internal.menu.domain.MenuType;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

/** 只使用固定独立库验证菜单功能；不清理、不写入用户预览f01_test。 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "F04_MYSQL_TEST", matches = "true")
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:mysql://127.0.0.1:43316/f04_menu_function_test?connectionTimeZone=UTC",
      "spring.datasource.username=root",
      "spring.datasource.password=f01_local_test",
      "platform.bootstrap.username=f04admin",
      "platform.bootstrap.password=F04.integration.password!",
      "platform.security.session.store=DB"
    })
class MenuFunctionTest {
  @Autowired
  @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping")
  org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping mappings;

  @Test
  void exportApiCoverageBaseline() throws Exception {
    var rows = new java.util.ArrayList<Map<String, Object>>();
    mappings
        .getHandlerMethods()
        .forEach(
            (mapping, handler) ->
                mapping.getPatternValues().stream()
                    .filter(path -> path.startsWith("/api/"))
                    .forEach(
                        path ->
                            rows.add(
                                Map.of(
                                    "path",
                                    path,
                                    "methods",
                                    mapping.getMethodsCondition().getMethods().stream()
                                        .map(Enum::name)
                                        .toList(),
                                    "handler",
                                    handler.getBeanType().getSimpleName()
                                        + "."
                                        + handler.getMethod().getName()))));
    java.nio.file.Files.writeString(
        java.nio.file.Path.of("../../.codex-local/f04-api-mappings.json"),
        json.writeValueAsString(rows));
    assertThat(rows).isNotEmpty();
  }

  @Autowired MenuService menus;
  @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
  @Autowired javax.sql.DataSource dataSource;
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @MockitoSpyBean AuditTrail audit;

  @BeforeEach
  void protectPreview() throws Exception {
    try (var c = dataSource.getConnection()) {
      assertThat(c.getCatalog()).isEqualTo("f04_menu_function_test");
    }
    // 仅退役本类固定编码格式的旧夹具，避免重复回归累计撞到1000节点容量；不清理预览或种子。
    jdbc.update(
        "UPDATE sys_menu_node SET deleted_at=UTC_TIMESTAMP(6),version=version+1 WHERE code REGEXP ? AND deleted_at IS NULL",
        "^m[0-9a-f]{32}$");
    reset((AuditTrail) org.springframework.test.util.AopTestUtils.getUltimateTargetObject(audit));
    RbacFunctionTest.bootstrap();
  }

  private MenuNode directory(String parent) {
    String code = "m" + java.util.UUID.randomUUID().toString().replace("-", "");
    return menus.create(
        new MenuInput(
            code,
            "菜单" + code,
            MenuType.DIRECTORY,
            parent,
            null,
            null,
            null,
            0,
            MenuStatus.ENABLED,
            false,
            null));
  }

  @Test
  void permanentCodeAndDatabasePaginationWithChineseAreCorrect() {
    var root = directory(null);
    for (int i = 0; i < 101; i++) directory(root.id());
    var page =
        menus.page(new MenuStore.Filter(root.id(), false, "菜单", MenuType.DIRECTORY, null, 2, 100));
    assertThat(page.total()).isEqualTo(101);
    assertThat(page.items()).hasSize(1);
    var n = page.items().getFirst();
    n = menus.status(n.id(), n.version(), MenuStatus.DISABLED, "功能验证停用");
    menus.delete(n.id(), n.version(), "功能验证删除");
    String code = n.code();
    assertThatThrownBy(
            () ->
                menus.create(
                    new MenuInput(
                        code,
                        "不可复用",
                        MenuType.DIRECTORY,
                        root.id(),
                        null,
                        null,
                        null,
                        0,
                        MenuStatus.ENABLED,
                        false,
                        null)))
        .isInstanceOf(RuntimeException.class);
    assertThat(menus.page(new MenuStore.Filter(root.id(), false, null, null, null, 2, 100)).items())
        .isEmpty();
  }

  @Test
  void treeCycleAndConcurrentMutualMoveAreRejected() throws Exception {
    var a = directory(null);
    var b = directory(null);
    try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
      var first = pool.submit(() -> attemptMove(a, b));
      var second = pool.submit(() -> attemptMove(b, a));
      assertThat(java.util.List.of(first.get(), second.get()))
          .containsExactlyInAnyOrder(true, false);
    }
  }

  private boolean attemptMove(MenuNode a, MenuNode b) {
    RbacFunctionTest.bootstrap();
    try {
      menus.move(a.id(), a.version(), b.id(), "并发互移验证");
      return true;
    } catch (BusinessException e) {
      return false;
    }
  }

  @Test
  void statusKeepsOriginalChildrenAndHiddenIsPresentationOnly() {
    var a = directory(null);
    var b = directory(a.id());
    b = menus.status(b.id(), b.version(), MenuStatus.DISABLED, "先停用子目录");
    a = menus.status(a.id(), a.version(), MenuStatus.DISABLED, "停用整棵子树");
    assertThat(menus.detail(b.id()).status()).isEqualTo(MenuStatus.DISABLED);
    a = menus.status(a.id(), a.version(), MenuStatus.ENABLED, "恢复原有启用项");
    assertThat(menus.detail(b.id()).status()).isEqualTo(MenuStatus.DISABLED);
    var hidden = menus.update(a.id(), a.version(), a.name(), null, 0, true, null);
    assertThat(hidden.hidden()).isTrue();
    assertThat(hidden.status()).isEqualTo(MenuStatus.ENABLED);
  }

  @Test
  void protectedEntryAndStaleVersionsCannotBeOverwritten() {
    RbacFunctionTest.bootstrap();
    var n = directory(null);
    menus.update(n.id(), n.version(), "新名称", null, 2, false, null);
    assertThatThrownBy(() -> menus.update(n.id(), n.version(), "过时", null, 3, false, null))
        .isInstanceOf(BusinessException.class);
    var seed =
        menus.all().stream().filter(x -> "menus".equals(x.pageKey())).findFirst().orElseThrow();
    assertThatThrownBy(() -> menus.status(seed.id(), seed.version(), MenuStatus.DISABLED, "不得停用入口"))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> menus.move(seed.id(), seed.version(), null, "不得移动入口"))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void auditFailureRollsBackNodeAndRevision() {
    long count = jdbc.queryForObject("SELECT COUNT(*) FROM sys_menu_node", Long.class);
    long revision = menus.revision();
    doThrow(new IllegalStateException("注入公共审计失败"))
        .when(
            (AuditTrail) org.springframework.test.util.AopTestUtils.getUltimateTargetObject(audit))
        .record(any());
    assertThatThrownBy(() -> directory(null)).isInstanceOf(IllegalStateException.class);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_menu_node", Long.class))
        .isEqualTo(count);
    assertThat(menus.revision()).isEqualTo(revision);
    reset((AuditTrail) org.springframework.test.util.AopTestUtils.getUltimateTargetObject(audit));
  }

  @Test
  void childrenAndUnknownCatalogBindingsBlockDeletionAndCreation() {
    var a = directory(null);
    directory(a.id());
    var disabled = menus.status(a.id(), a.version(), MenuStatus.DISABLED, "验证引用阻断");
    assertThatThrownBy(() -> menus.delete(disabled.id(), disabled.version(), "不允许级联删除"))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(
            () ->
                menus.create(
                    new MenuInput(
                        "unknown.page",
                        "未知页面",
                        MenuType.PAGE,
                        null,
                        "not-shipped",
                        null,
                        null,
                        0,
                        MenuStatus.ENABLED,
                        false,
                        null)))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(
            () ->
                menus.create(
                    new MenuInput(
                        "unknown.button",
                        "未知按钮",
                        MenuType.BUTTON,
                        null,
                        null,
                        "not-shipped",
                        null,
                        0,
                        MenuStatus.ENABLED,
                        false,
                        null)))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void realHttpAuthenticationCsrfVersionAndNavigationAreEnforced() throws Exception {
    org.springframework.security.test.context.TestSecurityContextHolder.clearContext();
    var anonymous = new RbacTestClient(mvc, json);
    assertThat(anonymous.getPath("/api/v1/menu-nodes").getResponse().getStatus()).isEqualTo(401);
    var client = new RbacTestClient(mvc, json);
    assertThat(
            client
                .login("BOOTSTRAP", "f04admin", "F04.integration.password!")
                .getResponse()
                .getStatus())
        .isEqualTo(200);
    assertThat(client.getPath("/api/v1/me/navigation").getResponse().getContentAsString())
        .contains("菜单维护");
    RbacFunctionTest.bootstrap();
    var n = directory(null);
    assertThat(
            client
                .write(
                    "POST",
                    "/api/v1/menu-nodes/" + n.id() + "/delete",
                    Map.of("reason", "缺少版本"),
                    null)
                .getResponse()
                .getStatus())
        .isEqualTo(428);
    assertThat(
            client
                .write(
                    "POST",
                    "/api/v1/menu-nodes/" + n.id() + "/delete",
                    Map.of("reason", "版本过时"),
                    "\"99\"")
                .getResponse()
                .getStatus())
        .isEqualTo(412);
  }
}
