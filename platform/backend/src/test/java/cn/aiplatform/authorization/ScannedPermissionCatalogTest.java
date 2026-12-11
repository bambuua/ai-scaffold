package cn.aiplatform.authorization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cn.aiplatform.authorization.contract.PermissionDefinition;
import cn.aiplatform.authorization.internal.catalog.infrastructure.PublishedPermissionCatalog;
import cn.aiplatform.shared.security.ApiAccess;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** 使用框架真实映射注册验证发现及失败关闭，不读取手写URL目录。 */
class ScannedPermissionCatalogTest {
  @Test
  void declaredNewEndpointIsAutomaticallyRegistered() throws Exception {
    var mapping = new RequestMappingHandlerMapping();
    mapping.registerMapping(
        RequestMappingInfo.paths("/api/v1/new-feature").methods(RequestMethod.POST).build(),
        new Handlers(),
        Handlers.class.getDeclaredMethod("protectedApi"));
    var result = PublishedPermissionCatalog.scan(mapping, Map.of("example.create", definition()));
    assertThat(result).hasSize(1);
    assertThat(result.getFirst().path()).isEqualTo("/api/v1/new-feature");
    assertThat(result.getFirst().permissionCode()).isEqualTo("example.create");
  }

  @Test
  void missingDeclarationDoesNotBecomePublic() throws Exception {
    assertRejected("missing", Map.of(), false);
  }

  @Test
  void unknownPermissionFailsClosed() throws Exception {
    assertRejected("protectedApi", Map.of(), false);
  }

  @Test
  void publicEndpointCannotSmuggleRolePermission() throws Exception {
    assertRejected("invalidPublic", Map.of("example.create", definition()), false);
  }

  @Test
  void unsupportedMappingConditionsCannotBeCollapsed() throws Exception {
    assertRejected("publicApi", Map.of(), true);
  }

  @Test
  void explicitPublicEndpointHasNoAssignablePermission() throws Exception {
    var mapping = new RequestMappingHandlerMapping();
    mapping.registerMapping(
        RequestMappingInfo.paths("/api/v1/public").methods(RequestMethod.GET).build(),
        new Handlers(),
        Handlers.class.getDeclaredMethod("publicApi"));
    assertThat(PublishedPermissionCatalog.scan(mapping, Map.of()).getFirst().permissionCode())
        .isNull();
  }

  private void assertRejected(
      String method, Map<String, PermissionDefinition> definitions, boolean params)
      throws Exception {
    var mapping = new RequestMappingHandlerMapping();
    var builder = RequestMappingInfo.paths("/api/v1/example").methods(RequestMethod.GET);
    if (params) builder.params("kind=one");
    mapping.registerMapping(
        builder.build(), new Handlers(), Handlers.class.getDeclaredMethod(method));
    assertThatThrownBy(() -> PublishedPermissionCatalog.scan(mapping, definitions))
        .isInstanceOf(IllegalStateException.class);
  }

  private PermissionDefinition definition() {
    return new PermissionDefinition(
        "example.create",
        "新增示例",
        "example",
        "EXAMPLE",
        "create",
        PermissionDefinition.DataMode.PLATFORM,
        PermissionDefinition.Risk.NORMAL,
        List.of());
  }

  static class Handlers {
    @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = "example.create", name = "测试接口用途")
    void protectedApi() {}

    @ApiAccess(kind = ApiAccess.Kind.PUBLIC, name = "测试接口用途")
    void publicApi() {}

    @ApiAccess(kind = ApiAccess.Kind.PUBLIC, permission = "example.create", name = "测试接口用途")
    void invalidPublic() {}

    void missing() {}
  }
}
