package cn.aiplatform.authorization.internal.rbac.application;

import cn.aiplatform.authorization.contract.PermissionCatalog;
import cn.aiplatform.authorization.internal.menu.application.MenuStore;
import cn.aiplatform.authorization.internal.menu.domain.MenuNode;
import cn.aiplatform.authorization.internal.menu.domain.MenuRules;
import cn.aiplatform.authorization.internal.menu.domain.MenuType;
import cn.aiplatform.authorization.internal.rbac.domain.RbacError;
import cn.aiplatform.authorization.internal.rbac.domain.Role;
import cn.aiplatform.authorization.internal.rbac.domain.RoleKind;
import cn.aiplatform.authorization.internal.rbac.domain.RoleStatus;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 仅引导域执行的角色写用例；短锁、完整集合校验与公共审计同事务。 */
@Service
@Transactional(rollbackFor = Exception.class)
public class RoleCommands {
  /** 角色权威存取。 */
  private final RoleStore roles;

  /** 菜单结构锁必须先于授权锁。 */
  private final MenuStore menus;

  /** 发行点与依赖，禁止任意字符串权限。 */
  private final PermissionCatalog catalog;

  /** 平台唯一审计入口。 */
  private final AuditTrail audit;

  /** 保护已经通过组织授予的自定义角色。 */
  private final cn.aiplatform.authorization.internal.organization.application.OrganizationGrantStore
      organizationGrants;

  /** 已认证主体的业务动作权限。 */
  private final cn.aiplatform.shared.security.ActionGuard actions;

  public RoleCommands(
      RoleStore roles,
      MenuStore menus,
      PermissionCatalog catalog,
      AuditTrail audit,
      cn.aiplatform.authorization.internal.organization.application.OrganizationGrantStore
          organizationGrants,
      cn.aiplatform.shared.security.ActionGuard actions) {
    this.actions = actions;
    this.roles = roles;
    this.menus = menus;
    this.catalog = catalog;
    this.audit = audit;
    this.organizationGrants = organizationGrants;
  }

  /**
   * 创建空授权自定义角色。
   *
   * @param code 永久编码
   * @param name 显示名称
   * @param description 可空说明
   * @param sortOrder 0至99999顺序
   * @return 新快照
   */
  public Role create(String code, String name, String description, int sortOrder) {
    actions.requireCurrent("rbac.role.create");
    lock();
    if (code == null || !code.matches("[a-z][a-z0-9._-]{2,63}") || code.equals("platform.admin"))
      bad("角色编码格式无效或属于保留编码");
    var r =
        new Role(
            UUID.randomUUID().toString(),
            code,
            text(name, 64),
            nullable(description),
            RoleKind.CUSTOM,
            RoleStatus.ENABLED,
            order(sortOrder),
            1,
            null);
    roles.insert(r);
    saved("ROLE_CREATE", r, Map.of("code", code, "name", r.name()));
    return roles.find(r.id());
  }

  /**
   * 修改资料，禁止内置角色。
   *
   * @param id 角色ID
   * @param version 原资料版本
   * @param name 名称
   * @param description 说明
   * @param sortOrder 顺序
   * @return 最新快照
   */
  public Role update(String id, long version, String name, String description, int sortOrder) {
    actions.requireCurrent("rbac.role.update");
    lock();
    var old = checked(id, version);
    custom(old);
    var r =
        new Role(
            id,
            old.code(),
            text(name, 64),
            nullable(description),
            old.kind(),
            old.status(),
            order(sortOrder),
            version + 1,
            old.updatedAt());
    roles.update(r, version);
    saved("ROLE_UPDATE", r, Map.of("before", old, "after", r));
    return roles.find(id);
  }

  /**
   * 启停保留角色关联，后续请求重查权威状态。
   *
   * @param id 角色ID
   * @param version 原资料版本
   * @param status 新状态
   * @param reason 必需原因
   * @return 最新快照
   */
  public Role status(String id, long version, RoleStatus status, String reason) {
    actions.requireCurrent("rbac.role.status");
    lock();
    var old = checked(id, version);
    custom(old);
    reason = reason(reason);
    if (status == null) bad("请选择状态");
    if (old.status() == status) return old;
    var r =
        new Role(
            id,
            old.code(),
            old.name(),
            old.description(),
            old.kind(),
            status,
            old.sortOrder(),
            version + 1,
            old.updatedAt());
    roles.update(r, version);
    saved(
        status == RoleStatus.ENABLED ? "ROLE_ENABLE" : "ROLE_DISABLE",
        r,
        Map.of("reason", reason, "before", old.status(), "after", status));
    return roles.find(id);
  }

  /**
   * 无成员的停用角色可删除，编码永久保留。
   *
   * @param id 角色ID
   * @param version 原资料版本
   * @param reason 原因
   */
  public void delete(String id, long version, String reason) {
    actions.requireCurrent("rbac.role.delete");
    lock();
    var r = checked(id, version);
    custom(r);
    reason = reason(reason);
    if (r.status() != RoleStatus.DISABLED)
      throw new BusinessException(RbacError.ROLE_DISABLED, "请先停用角色");
    if (roles.memberCounts(java.util.List.of(id)).getOrDefault(id, 0L) > 0)
      throw new BusinessException(RbacError.ROLE_IN_USE, "请先撤销所有成员关联");
    if (organizationGrants.roleReferenced(id))
      throw new BusinessException(CommonCode.DATA_CONFLICT, "请先撤销该角色的组织授予");
    roles.delete(id, version);
    saved("ROLE_DELETE", r, Map.of("reason", reason, "code", r.code()));
  }

  /**
   * 替换明确菜单与动作集合，绝不由勾选父目录隐式授予后代。
   *
   * @param id 角色ID
   * @param revision 授权集合原版本
   * @param menuIds 完整节点集合
   * @param codes 完整动作集合
   * @param reason 原因
   * @return 保存后的全局授权版本
   */
  public long permissions(
      String id, long revision, Set<String> menuIds, Set<String> codes, String reason) {
    actions.requireCurrent("rbac.role.permissions");
    lock();
    version(revision);
    var r = detail(id);
    custom(r);
    reason = reason(reason);
    if (menuIds == null || codes == null || menuIds.size() > 1000 || codes.size() > 500)
      bad("授权集合缺失或超过上限");
    var nodes = menus.all().stream().collect(Collectors.toMap(MenuNode::id, n -> n));
    for (String code : codes) {
      var p = catalog.permissions().get(code);
      if (p == null) throw new BusinessException(RbacError.UNKNOWN_PERMISSION, "包含未登记的权限点");
      if (!codes.containsAll(p.requires()))
        throw new BusinessException(RbacError.GRANT_DEPENDENCY_MISSING, "请先明确补齐动作所需的读取权限");
    }
    for (String nodeId : menuIds) {
      var n = nodes.get(nodeId);
      if (n == null || !MenuRules.enabled(n, nodes))
        throw new BusinessException(RbacError.MENU_NOT_GRANTABLE, "菜单不存在或其上级已停用，请明确移除失效项");
      if (n.type() != MenuType.DIRECTORY && !codes.contains(n.permissionCode()))
        throw new BusinessException(RbacError.GRANT_DEPENDENCY_MISSING, "选择页面/按钮时必须明确勾选对应动作点");
      if (n.type() == MenuType.BUTTON
          && (nodes.get(n.parentId()) == null
              || !codes.contains(nodes.get(n.parentId()).permissionCode())))
        throw new BusinessException(
            RbacError.GRANT_DEPENDENCY_MISSING, "按钮必须具有所属页面的读取权限，导航入口可独立隐藏");
    }
    var beforeMenus = roles.menuIds(id);
    var beforeCodes = roles.permissionCodes(id);
    if (beforeMenus.equals(menuIds) && beforeCodes.equals(codes)) return roles.revision();
    roles.replacePermissions(id, menuIds, codes);
    saved(
        "ROLE_PERMISSIONS_CHANGE",
        r,
        Map.of(
            "addedMenus",
            minus(menuIds, beforeMenus),
            "removedMenus",
            minus(beforeMenus, menuIds),
            "addedPermissions",
            minus(codes, beforeCodes),
            "removedPermissions",
            minus(beforeCodes, codes),
            "reason",
            reason));
    return roles.revision();
  }

  /**
   * 取得存在角色供其他用例组合。
   *
   * @param id 角色ID
   * @return 未删除角色
   */
  public Role detail(String id) {
    var r = roles.find(id);
    if (r == null) throw new BusinessException(RbacError.ROLE_NOT_FOUND, "角色不存在或已删除");
    return r;
  }

  private void lock() {
    menus.lock();
    roles.lock();
  }

  private Role checked(String id, long version) {
    var r = detail(id);
    if (r.version() != version)
      throw new BusinessException(CommonCode.ETAG_MISMATCH, "角色资料已更新，请刷新");
    return r;
  }

  private void custom(Role r) {
    if (r.kind() == RoleKind.BUILTIN)
      throw new BusinessException(RbacError.ROLE_PROTECTED, "内置角色配置受保护，请通过用户关联授予或撤销");
  }

  private void version(long revision) {
    if (roles.revision() != revision)
      throw new BusinessException(CommonCode.ETAG_MISMATCH, "授权集合已变化，请刷新后重新确认差异");
  }

  private void saved(String action, Role r, Map<String, Object> details) {
    roles.advance();
    audit.record(AuditEvent.success("authorization", action, "ROLE", r.id(), details));
  }

  private static Object minus(Set<String> a, Set<String> b) {
    var values = a.stream().filter(x -> !b.contains(x)).sorted().toList();
    if (values.size() <= 100) return values;
    return Map.of(
        "count",
        values.size(),
        "sample",
        values.subList(0, 100),
        "sha256",
        cn.aiplatform.shared.security.ContentDigest.sha256(
            String.join("\n", values).getBytes(java.nio.charset.StandardCharsets.UTF_8)),
        "truncated",
        true);
  }

  private static String text(String s, int max) {
    if (s == null || s.isBlank() || s.strip().length() > max) bad("必填内容为空或超出长度");
    return s.strip();
  }

  private static String nullable(String s) {
    if (s != null && s.length() > 500) bad("说明最多500字");
    return s == null ? null : s.strip();
  }

  private static String reason(String s) {
    String r = text(s, 200);
    if (r.length() < 2) bad("原因至少2个字符");
    return r;
  }

  private static int order(int n) {
    if (n < 0 || n > 99999) bad("排序须为0—99999");
    return n;
  }

  private static void bad(String message) {
    throw new BusinessException(CommonCode.VALIDATION_ERROR, message);
  }
}
