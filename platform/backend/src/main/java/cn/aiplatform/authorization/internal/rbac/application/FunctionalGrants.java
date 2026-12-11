package cn.aiplatform.authorization.internal.rbac.application;

import cn.aiplatform.authorization.contract.PermissionCatalog;
import cn.aiplatform.authorization.internal.catalog.application.FunctionalCatalog;
import cn.aiplatform.authorization.internal.menu.application.MenuService;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 功能授权只是原显式集合的中文投影，完整集合仍交给唯一写用例校验。 */
@Service
public class FunctionalGrants {
  /** 原角色集合查询。 */
  private final RoleQueries queries;

  /** 原子授权写入。 */
  private final RoleCommands commands;

  /** 元信息和版本。 */
  private final FunctionalCatalog catalog;

  /** 稳定菜单及实际展示。 */
  private final MenuService menus;

  /** 后端操作定义和实际接口。 */
  private final PermissionCatalog permissions;

  /** 有效角色及权限来源一次批量读取。 */
  private final RoleStore roles;

  public FunctionalGrants(
      RoleQueries queries,
      RoleCommands commands,
      FunctionalCatalog catalog,
      MenuService menus,
      PermissionCatalog permissions,
      RoleStore roles) {
    this.queries = queries;
    this.commands = commands;
    this.catalog = catalog;
    this.menus = menus;
    this.permissions = permissions;
    this.roles = roles;
  }

  /**
   * 一致性读取原集合和功能/按钮投影，不因筛选丢失历史关联。
   *
   * @param id 角色ID
   * @return 完整集合及只读目录
   */
  @Transactional(readOnly = true)
  public Map<String, Object> read(String id) {
    return Map.of(
        "pageDigest",
        catalog.pageDigest(),
        "grants",
        queries.permissions(id),
        "nodes",
        menus.all(),
        "pages",
        catalog.pages(),
        "points",
        permissions.permissions().values(),
        "bindings",
        permissions.bindings(),
        "catalogRevision",
        catalog.revision());
  }

  /**
   * 查看多角色操作并集及来源；不冒充账号状态或资源实例最终授权。
   *
   * @param userId 已存在用户
   * @return 操作来源及当前范围就绪结果
   */
  @Transactional(readOnly = true)
  public Map<String, Object> userAccess(String userId) {
    var assigned = queries.userRoles(userId);
    var snapshot = roles.access(userId);
    var sources =
        roles.permissionSources(userId).stream()
            .collect(java.util.stream.Collectors.groupingBy(RoleStore.PermissionSource::code));
    var rows =
        sources.keySet().stream()
            .sorted()
            .map(
                code -> {
                  var p = permissions.permissions().get(code);
                  boolean ready = ActionAuthorizationService.grantedAndReady(p, snapshot);
                  return Map.of(
                      "code",
                      code,
                      "name",
                      p == null ? code : p.name(),
                      "ready",
                      ready,
                      "reason",
                      ready ? "角色操作已授予；执行仍校验账户、近期认证及资源实例" : "受保护或资源范围尚未就绪",
                      "sources",
                      sources.get(code));
                })
            .toList();
    return Map.of("items", rows, "roles", assigned.roles(), "authRevision", snapshot.revision());
  }

  /**
   * 当前目录下保存显式集合，不在服务端暗补读取或写入权限。
   *
   * @param id 角色ID
   * @param revision 原授权版本
   * @param menuIds 完整导航和按钮展示关联
   * @param codes 完整业务动作
   * @param reason 原因
   * @param catalogRevision 草稿使用的发行版本
   * @param frontend 浏览器制品页面摘要
   * @return 新授权版本
   */
  @Transactional(rollbackFor = Exception.class)
  public long save(
      String id,
      long revision,
      Set<String> menuIds,
      Set<String> codes,
      String reason,
      String catalogRevision,
      String frontend) {
    catalog.checkFrontend(frontend);
    catalog.check(catalogRevision);
    return commands.permissions(id, revision, menuIds, codes, reason);
  }
}
