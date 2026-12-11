package cn.aiplatform.authorization.internal.rbac.interfaces.http;

import cn.aiplatform.authorization.contract.ActionAuthorization;
import cn.aiplatform.authorization.contract.AuthorizationPermissions;
import cn.aiplatform.authorization.contract.PermissionCatalog;
import cn.aiplatform.authorization.contract.PermissionDefinition;
import cn.aiplatform.authorization.internal.rbac.application.AuthorizationActor;
import cn.aiplatform.authorization.internal.rbac.application.RoleStore;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ApiAccess;
import cn.aiplatform.shared.web.PageResult;
import java.util.List;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 只读权限目录及本人权限来源，不提供任意路径或权限表达式编辑入口。 */
@RestController
public class PermissionController {
  /** 随制品发行目录。 */
  private final PermissionCatalog catalog;

  /** 唯一动作判定。 */
  private final ActionAuthorization actions;

  /** 当前主体角色来源。 */
  private final RoleStore roles;

  /** 角色的精确接口授权投影。 */
  private final cn.aiplatform.authorization.internal.resource.application.ResourceStore resources;

  public PermissionController(
      PermissionCatalog catalog,
      ActionAuthorization actions,
      RoleStore roles,
      cn.aiplatform.authorization.internal.resource.application.ResourceStore resources) {
    this.catalog = catalog;
    this.actions = actions;
    this.roles = roles;
    this.resources = resources;
  }

  /**
   * 浏览有界发行目录，非数据库管理列表。
   *
   * @param module 模块筛选
   * @param resourceType 资源类型筛选
   * @param keyword 名称/编码关键词
   * @param pageNum 页码
   * @param pageSize 最大100
   * @return 权限点、资源和HTTP关联
   */
  @GetMapping("/api/v1/permission-catalog")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_READ,
      name = "浏览有界发行目录，非数据库管理列表。")
  public PageResult<Point> catalog(
      @RequestParam(required = false) String module,
      @RequestParam(required = false) String resourceType,
      @RequestParam(defaultValue = "") String keyword,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "100") int pageSize) {
    if (pageNum < 1 || pageSize < 1 || pageSize > 100 || keyword.length() > 64)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "目录筛选或分页参数无效");
    var all =
        catalog.permissions().values().stream()
            .filter(p -> module == null || p.module().equals(module))
            .filter(p -> resourceType == null || p.resourceType().equals(resourceType))
            .filter(p -> p.code().contains(keyword) || p.name().contains(keyword))
            .sorted(java.util.Comparator.comparing(PermissionDefinition::code))
            .map(
                p ->
                    new Point(
                        p,
                        catalog.bindings().stream()
                            .filter(b -> p.code().equals(b.permissionCode()))
                            .toList()))
            .toList();
    return new PageResult<>(
        all.stream().skip((long) (pageNum - 1) * pageSize).limit(pageSize).toList(),
        all.size(),
        pageNum,
        pageSize);
  }

  /**
   * 本人动作与角色来源；动作存在不意味着F05资源可访问。
   *
   * @return 当前可信主体的明确授权与版本
   */
  @GetMapping("/api/v1/me/permissions")
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "本人动作与角色来源；动作存在不意味着F05资源可访问。")
  public MePermissions me() {
    var subject = AuthorizationActor.subject();
    var snapshot = subject.kind().equals("USER") ? roles.access(subject.userId()) : null;
    return new MePermissions(
        actions.permissions(subject),
        snapshot == null ? Set.of("BOOTSTRAP") : snapshot.roles(),
        snapshot == null ? roles.revision() : snapshot.revision(),
        catalog.version(),
        subject.kind().equals("BOOTSTRAP"),
        snapshot == null ? Set.of() : resources.grantedEndpoints(subject.userId()));
  }

  /** 定义及对应真实接口。 */
  public record Point(
      /** 发行定义。 */
      PermissionDefinition definition,
      /** 同一动作的API。 */
      List<PermissionCatalog.Binding> apiBindings) {}

  /** 本人权限，不返回其他主体凭据。 */
  public record MePermissions(
      /** 明确点并集。 */
      Set<String> permissions,
      /** 角色来源。 */
      Set<String> roleCodes,
      /** 授权版本。 */
      long authRevision,
      /** 发行目录版本。 */
      int catalogVersion,
      /** 是否引导域。 */
      boolean bootstrap,
      /** 明确授予的接口键，数据可见性仍由服务端判断。 */
      Set<String> endpoints) {}
}
