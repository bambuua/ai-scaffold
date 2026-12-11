package cn.aiplatform.authorization.internal.resource.application;

import cn.aiplatform.authorization.contract.ApiAuthorization;
import cn.aiplatform.authorization.contract.PermissionCatalog;
import cn.aiplatform.authorization.internal.menu.application.MenuStore;
import cn.aiplatform.authorization.internal.menu.domain.MenuNode;
import cn.aiplatform.authorization.internal.menu.domain.MenuRules;
import cn.aiplatform.authorization.internal.menu.domain.MenuType;
import cn.aiplatform.authorization.internal.rbac.application.RoleStore;
import cn.aiplatform.authorization.internal.rbac.domain.RoleKind;
import cn.aiplatform.authorization.internal.resource.domain.ApiResource;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ActorIdentity;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 菜单展示、按钮展示、精确接口授权的独立集合用例；关联接口仅提供复制建议。 */
@Service
public class ResourceGrants implements ApiAuthorization {
  /** 接口目录与精确关系权威。 */
  private final ResourceStore resources;

  /** 实际MVC声明及不可编辑的业务安全边界。 */
  private final PermissionCatalog catalog;

  /** 角色及全局授权版本。 */
  private final RoleStore roles;

  /** 菜单结构及首位锁顺序。 */
  private final MenuStore menus;

  /** 全平台同事务审计入口。 */
  private final AuditTrail audit;

  /** 已认证主体的业务动作权限。 */
  private final cn.aiplatform.shared.security.ActionGuard actions;

  public ResourceGrants(
      ResourceStore resources,
      PermissionCatalog catalog,
      RoleStore roles,
      MenuStore menus,
      AuditTrail audit,
      cn.aiplatform.shared.security.ActionGuard actions) {
    this.actions = actions;
    this.resources = resources;
    this.catalog = catalog;
    this.roles = roles;
    this.menus = menus;
    this.audit = audit;
  }

  /** 登记真实接口并仅在首次升级时等价迁移旧授权；后续新增接口不会自动分配给角色。 */
  @Transactional(rollbackFor = Exception.class)
  public void register() {
    menus.lock();
    roles.lock();
    boolean first = !resources.initialized();
    for (var b : catalog.bindings()) {
      if (b.kind() != PermissionCatalog.AccessKind.PROTECTED) continue;
      String id =
          UUID.nameUUIDFromBytes((b.method() + " " + b.path()).getBytes(StandardCharsets.UTF_8))
              .toString();
      resources.register(
          new ApiResource(id, b.method(), b.path(), b.name(), b.permissionCode(), true));
    }
    if (first) {
      resources.migrateLegacy();
      resources.initializedComplete();
    }
  }

  @Override
  public boolean allowed(ActorIdentity.Subject subject, String method, String path) {
    return subject.kind().equals("BOOTSTRAP") || resources.allowed(subject.userId(), method, path);
  }

  /**
   * 读取完整三类授权及菜单建议关联，筛选不得丢弃未显示的已选项。
   *
   * @param id 角色ID
   * @return 完整草稿基线
   */
  @Transactional(readOnly = true)
  public Map<String, Object> read(String id) {
    role(id);
    var nodes = menus.all();
    var selected = roles.menuIds(id);
    var links = resources.menuBindings();
    return Map.of(
        "menuIds",
        nodes.stream()
            .filter(n -> n.type() != MenuType.BUTTON && selected.contains(n.id()))
            .map(MenuNode::id)
            .toList(),
        "buttonIds",
        nodes.stream()
            .filter(n -> n.type() == MenuType.BUTTON && selected.contains(n.id()))
            .map(MenuNode::id)
            .toList(),
        "apiIds",
        resources.roleApis(id),
        "nodes",
        nodes,
        "apis",
        activeApis(),
        "bindings",
        links,
        "points",
        catalog.permissions().values(),
        "authRevision",
        roles.revision(),
        "menuRevision",
        menus.revision());
  }

  /**
   * 保存三类独立集合；绝不根据菜单或按钮自动增删接口。
   *
   * @param id 自定义角色ID
   * @param revision 原授权版本
   * @param menuRevision 原菜单结构及关联版本
   * @param menuIds 完整菜单集合
   * @param buttonIds 完整按钮集合
   * @param apiIds 完整精确接口集合
   * @param reason 变更原因
   * @return 最新授权版本
   */
  @Transactional(rollbackFor = Exception.class)
  public long save(
      String id,
      long revision,
      long menuRevision,
      Set<String> menuIds,
      Set<String> buttonIds,
      Set<String> apiIds,
      String reason) {
    actions.requireCurrent("rbac.role.permissions");
    menus.lock();
    roles.lock();
    var r = role(id);
    if (r.kind() == RoleKind.BUILTIN) throw new BusinessException(CommonCode.FORBIDDEN, "内置角色受保护");
    checkVersion(revision, roles.revision());
    checkVersion(menuRevision, menus.revision());
    reason(reason);
    if (menuIds == null
        || buttonIds == null
        || apiIds == null
        || menuIds.size() + buttonIds.size() > 1000
        || apiIds.size() > 2000) bad("授权集合缺失或超过容量");
    var nodes = menus.all().stream().collect(Collectors.toMap(MenuNode::id, n -> n));
    for (String n : menuIds) checkNode(n, false, nodes);
    for (String n : buttonIds) checkNode(n, true, nodes);
    var apiIndex = activeApis().stream().collect(Collectors.toMap(ApiResource::id, a -> a));
    Set<String> codes = new HashSet<>();
    for (String idValue : apiIds) {
      var a = apiIndex.get(idValue);
      if (a == null || !a.enabled()) bad("接口已移除或停用，请刷新并明确移除失效项");
      var p = catalog.permissions().get(a.permissionCode());
      if (p == null) bad("接口对应的权限定义已移除");
      codes.add(a.permissionCode());
    }
    // 旧动作表仅作为内部业务守卫的投影；精确HTTP授权始终额外检查sys_role_api。
    var httpCodes =
        catalog.bindings().stream()
            .map(PermissionCatalog.Binding::permissionCode)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    roles.permissionCodes(id).stream().filter(c -> !httpCodes.contains(c)).forEach(codes::add);
    var selected = new HashSet<>(menuIds);
    selected.addAll(buttonIds);
    var beforeMenus = roles.menuIds(id);
    var beforeApis = resources.roleApis(id);
    if (beforeMenus.equals(selected) && beforeApis.equals(apiIds)) return roles.revision();
    roles.replacePermissions(id, selected, codes);
    resources.replaceRoleApis(id, apiIds);
    roles.advance();
    audit.record(
        AuditEvent.success(
            "authorization",
            "ROLE_RESOURCE_GRANTS_CHANGE",
            "ROLE",
            id,
            Map.of(
                "addedNodes",
                difference(selected, beforeMenus),
                "removedNodes",
                difference(beforeMenus, selected),
                "addedApis",
                difference(apiIds, beforeApis),
                "removedApis",
                difference(beforeApis, apiIds),
                "reason",
                reason)));
    return roles.revision();
  }

  /**
   * 查看菜单或按钮的建议接口，不推导角色权限。
   *
   * @param id 节点ID
   * @return 完整接口候选和已关联集合
   */
  @Transactional(readOnly = true)
  public Map<String, Object> bindings(String id) {
    node(id);
    return Map.of(
        "apiIds", resources.menuApis(id), "apis", activeApis(), "menuRevision", menus.revision());
  }

  /**
   * 修改建议关联；已有角色精确接口集合保持原样。
   *
   * @param id 页面或按钮ID
   * @param revision 原菜单版本
   * @param apiIds 完整建议接口
   * @param reason 操作依据
   * @return 最新菜单版本
   */
  @Transactional(rollbackFor = Exception.class)
  public long bind(String id, long revision, Set<String> apiIds, String reason) {
    actions.requireCurrent("menu.update");
    menus.lock();
    roles.lock();
    node(id);
    checkVersion(revision, menus.revision());
    reason(reason);
    if (apiIds == null || apiIds.size() > 2000) bad("接口集合缺失或超限");
    var available =
        activeApis().stream()
            .filter(ApiResource::enabled)
            .map(ApiResource::id)
            .collect(Collectors.toSet());
    if (!available.containsAll(apiIds)) bad("含不存在、已下线或停用接口");
    var before = resources.menuApis(id);
    if (before.equals(apiIds)) return menus.revision();
    resources.replaceMenuApis(id, apiIds);
    menus.advance();
    audit.record(
        AuditEvent.success(
            "authorization",
            "MENU_API_BINDINGS_CHANGE",
            "MENU",
            id,
            Map.of(
                "addedApis",
                difference(apiIds, before),
                "removedApis",
                difference(before, apiIds),
                "reason",
                reason)));
    return menus.revision();
  }

  /**
   * @return 当前实际MVC接口，不包含已删除代码对应的历史记录
   */
  public List<ApiResource> activeApis() {
    var actual =
        catalog.bindings().stream()
            .filter(b -> b.kind() == PermissionCatalog.AccessKind.PROTECTED)
            .map(b -> b.method() + " " + b.path())
            .collect(Collectors.toSet());
    return resources.all().stream()
        .filter(a -> actual.contains(a.method() + " " + a.path()))
        .toList();
  }

  private void checkNode(String id, boolean button, Map<String, MenuNode> nodes) {
    var n = nodes.get(id);
    if (n == null || (n.type() == MenuType.BUTTON) != button || !MenuRules.enabled(n, nodes))
      bad("菜单类型错误或已停用，请刷新并处理失效项");
  }

  private cn.aiplatform.authorization.internal.rbac.domain.Role role(String id) {
    var r = roles.find(id);
    if (r == null) throw new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "角色不存在");
    return r;
  }

  private void node(String id) {
    var n = menus.find(id);
    if (n == null || n.type() == MenuType.DIRECTORY) bad("请选择页面或按钮");
  }

  private static void checkVersion(long expected, long current) {
    if (expected != current)
      throw new BusinessException(CommonCode.ETAG_MISMATCH, "配置已变化，请刷新后重新确认");
  }

  private static void reason(String value) {
    if (value == null || value.strip().length() < 2 || value.length() > 200) bad("请填写2—200字原因");
  }

  private static List<String> difference(Set<String> a, Set<String> b) {
    return a.stream().filter(v -> !b.contains(v)).sorted().toList();
  }

  private static void bad(String value) {
    throw new BusinessException(CommonCode.VALIDATION_ERROR, value);
  }
}
