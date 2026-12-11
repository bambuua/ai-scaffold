package cn.aiplatform.authorization.internal.rbac.application;

import cn.aiplatform.authorization.internal.menu.application.MenuStore;
import cn.aiplatform.authorization.internal.rbac.domain.RbacError;
import cn.aiplatform.authorization.internal.rbac.domain.RoleKind;
import cn.aiplatform.authorization.internal.rbac.domain.RoleStatus;
import cn.aiplatform.organization.api.OrganizationDirectory;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.user.api.UserIdentity;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 用户角色写入；组织→用户→菜单→授权锁，全部成员成功或整体回滚。 */
@Service
@Transactional(rollbackFor = Exception.class)
public class UserRoleCommands {
  /** 受保护管理员的固定角色ID，由迁移创建，不是普通用户自动拥有的角色。 */
  public static final String ADMIN_ROLE = "04000000-0000-0000-0000-000000000001";

  /** 用户权威状态及行锁。 */
  private final UserIdentity users;

  /** 全局组织结构锁，固定第一把。 */
  private final OrganizationDirectory organizations;

  /** 菜单锁，固定在用户之后。 */
  private final MenuStore menus;

  /** 角色关联及授权版本。 */
  private final RoleStore roles;

  /** 公共成功审计。 */
  private final AuditTrail audit;

  /** 已认证主体的业务动作权限。 */
  private final cn.aiplatform.shared.security.ActionGuard actions;

  public UserRoleCommands(
      UserIdentity users,
      OrganizationDirectory organizations,
      MenuStore menus,
      RoleStore roles,
      AuditTrail audit,
      cn.aiplatform.shared.security.ActionGuard actions) {
    this.actions = actions;
    this.users = users;
    this.organizations = organizations;
    this.menus = menus;
    this.roles = roles;
    this.audit = audit;
  }

  /**
   * 保存一个用户的完整自定义角色集合。
   *
   * @param userId 普通用户ID
   * @param desired 完整自定义角色ID，最多20个
   * @param revision 原授权版本
   * @param reason 原因
   * @return 最新授权版本
   */
  public long replace(String userId, Set<String> desired, long revision, String reason) {
    if (desired == null || desired.contains(ADMIN_ROLE) || desired.size() > 20)
      invalid("仅可提交自定义角色，最多20项");
    var locked = lock(Set.of(userId), revision);
    var current = roles.userRoles(userId);
    var next = new HashSet<>(desired);
    validateAdditions(userId, current, next, locked);
    save(userId, current, next, reason, "USER_ROLES_CHANGE");
    return roles.revision();
  }

  /**
   * 同一事务增减角色成员，禁止夹带受保护管理员角色。
   *
   * @param roleId 自定义角色ID
   * @param add 新增普通用户集合
   * @param remove 移除集合，可含资料缺失的历史用户ID
   * @param revision 原授权版本
   * @param reason 原因
   * @return 最新授权版本
   */
  public long members(
      String roleId, Set<String> add, Set<String> remove, long revision, String reason) {
    if (add == null
        || remove == null
        || add.size() + remove.size() > 100
        || add.stream().anyMatch(remove::contains)) invalid("成员批次最多100项，新增和移除不能重叠");
    var ids = new HashSet<>(add);
    ids.addAll(remove);
    var locked = lock(ids, revision);
    var role = roles.find(roleId);
    if (role == null) throw new BusinessException(RbacError.ROLE_NOT_FOUND, "角色不存在");
    if (role.kind() == RoleKind.BUILTIN)
      throw new BusinessException(RbacError.ROLE_PROTECTED, "管理员角色请在用户专用入口操作");
    for (String userId : ids) {
      var current = roles.userRoles(userId);
      var next = new HashSet<>(current);
      if (add.contains(userId)) next.add(roleId);
      else next.remove(roleId);
      validateAdditions(userId, current, next, locked);
      save(userId, current, next, reason, "USER_ROLES_CHANGE");
    }
    return roles.revision();
  }

  private Map<String, UserIdentity.Snapshot> lock(Set<String> ids, long revision) {
    actions.requireCurrent("rbac.user.roles");
    if (ids.stream().anyMatch(java.util.Objects::isNull) || ids.size() > 100) invalid("用户批次无效");
    organizations.lock();
    var locked =
        users.lockByIds(ids.stream().sorted().toList()).stream()
            .collect(Collectors.toMap(UserIdentity.Snapshot::id, x -> x));
    menus.lock();
    roles.lock();
    if (roles.revision() != revision)
      throw new BusinessException(CommonCode.ETAG_MISMATCH, "角色关联已变化，请刷新后重试");
    return locked;
  }

  private void validateAdditions(
      String userId,
      Set<String> current,
      Set<String> next,
      Map<String, UserIdentity.Snapshot> locked) {
    if (next.size() > 20) invalid("一个用户最多20个角色（含管理员）");
    var added = next.stream().filter(x -> !current.contains(x)).toList();
    if (!added.isEmpty()) {
      var user = locked.get(userId);
      if (user == null || !user.active() || !user.organizationValid())
        invalid("只能给有效组织中的ACTIVE普通用户新增角色");
    }
    for (String roleId : added) {
      var r = roles.find(roleId);
      if (r == null || r.status() != RoleStatus.ENABLED)
        throw new BusinessException(RbacError.ROLE_DISABLED, "不能新增不存在或已停用的角色");
    }
  }

  private void save(
      String userId, Set<String> old, Set<String> next, String reason, String action) {
    if (reason == null || reason.strip().length() < 2 || reason.strip().length() > 200)
      invalid("原因须为2—200个字符");
    if (old.equals(next)) return;
    roles.replaceUserRoles(userId, next);
    roles.advance();
    audit.record(
        AuditEvent.success(
            "authorization",
            action,
            "USER_ROLE",
            userId,
            Map.of(
                "added",
                next.stream().filter(x -> !old.contains(x)).toList(),
                "removed",
                old.stream().filter(x -> !next.contains(x)).toList(),
                "authRevision",
                roles.revision(),
                "reason",
                reason.strip())));
  }

  private static void invalid(String message) {
    throw new BusinessException(RbacError.ROLE_ASSIGNMENT_INVALID, message);
  }
}
