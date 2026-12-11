package cn.aiplatform.authorization.internal.organization.application;

import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant;
import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant.Coverage;
import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant.OrgType;
import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant.Status;
import cn.aiplatform.authorization.internal.rbac.application.RoleStore;
import cn.aiplatform.authorization.internal.rbac.domain.RoleKind;
import cn.aiplatform.authorization.internal.rbac.domain.RoleStatus;
import cn.aiplatform.organization.api.OrganizationDirectory;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.web.PageResult;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 组织角色配置；组织结构锁先于授权锁。 */
@Service
public class OrganizationGrants {
  /** 组织授予关系。 */
  private final OrganizationGrantStore store;

  /** 角色状态及授权版本。 */
  private final RoleStore roles;

  /** 组织引用权威。 */
  private final OrganizationDirectory organizations;

  /** 公共审计。 */
  private final AuditTrail audit;

  /** 已认证主体的业务动作权限。 */
  private final cn.aiplatform.shared.security.ActionGuard actions;

  public OrganizationGrants(
      OrganizationGrantStore store,
      RoleStore roles,
      OrganizationDirectory organizations,
      AuditTrail audit,
      cn.aiplatform.shared.security.ActionGuard actions) {
    this.actions = actions;
    this.store = store;
    this.roles = roles;
    this.organizations = organizations;
    this.audit = audit;
  }

  /** 创建与预览使用相同的目标契约。 */
  public record Target(OrgType type, String orgId, String roleId, Coverage coverage) {}

  /** 规则页与当前授权版本。 */
  public record View(PageResult<OrganizationGrant> page, long authRevision) {}

  /**
   * @param type 组织类型
   * @param id 组织锚点
   * @param number 页码
   * @param size 页大小
   * @return 授予页与版本
   */
  @Transactional(readOnly = true)
  public View page(OrgType type, String id, int number, int size) {
    actions.requireCurrent("rbac.role.read");
    bounds(number, size);
    return new View(store.page(type, id, number, size), roles.revision());
  }

  /**
   * @param target 目标组织、角色和覆盖方式
   * @param number 页码
   * @param size 页大小
   * @return 当前可覆盖的有效成员
   */
  @Transactional(readOnly = true)
  public PageResult<OrganizationGrantStore.Member> preview(Target target, int number, int size) {
    actions.requireCurrent("rbac.role.read");
    bounds(number, size);
    validate(target);
    return store.preview(target.type(), target.orgId(), target.coverage(), number, size);
  }

  /**
   * @param target 目标组织与角色
   * @param revision 原授权版本
   * @param reason 理由
   * @return 新授予
   */
  @Transactional(rollbackFor = Exception.class)
  public OrganizationGrant create(Target target, long revision, String reason) {
    lock(revision, reason);
    var role = validate(target);
    var n =
        new OrganizationGrant(
            UUID.randomUUID().toString(),
            target.type(),
            target.orgId(),
            target.roleId(),
            role.name(),
            target.coverage(),
            Status.ENABLED,
            1,
            null,
            actor());
    try {
      store.insert(n);
    } catch (org.springframework.dao.DuplicateKeyException e) {
      throw new BusinessException(CommonCode.DATA_CONFLICT, "该组织已配置此角色");
    }
    changed("ORG_ROLE_GRANT_CREATE", n.id(), reason, Map.of("grant", n));
    return store.find(n.id());
  }

  /**
   * @param id 授予ID
   * @param expected 授予原版本
   * @param revision 原授权版本
   * @param coverage 新覆盖方式
   * @param status 新状态
   * @param reason 理由
   * @return 最新授予
   */
  @Transactional(rollbackFor = Exception.class)
  public OrganizationGrant update(
      String id, long expected, long revision, Coverage coverage, Status status, String reason) {
    lock(revision, reason);
    var previous = existing(id);
    if (previous.version() != expected) conflict();
    if (coverage == null || status == null) invalid("覆盖方式和状态必填");
    if (status == Status.ENABLED)
      validate(new Target(previous.orgType(), previous.orgId(), previous.roleId(), coverage));
    if (coverage == previous.coverage() && status == previous.status()) return previous;
    var n =
        new OrganizationGrant(
            id,
            previous.orgType(),
            previous.orgId(),
            previous.roleId(),
            previous.roleName(),
            coverage,
            status,
            expected + 1,
            previous.updatedAt(),
            actor());
    if (store.update(n, expected) != 1) conflict();
    changed("ORG_ROLE_GRANT_UPDATE", id, reason, Map.of("before", previous, "after", n));
    return store.find(id);
  }

  /**
   * @param id 授予ID
   * @param expected 授予原版本
   * @param revision 原授权版本
   * @param reason 理由
   */
  @Transactional(rollbackFor = Exception.class)
  public void revoke(String id, long expected, long revision, String reason) {
    lock(revision, reason);
    var old = existing(id);
    if (store.delete(id, expected) != 1) conflict();
    changed("ORG_ROLE_GRANT_REVOKE", id, reason, Map.of("before", old));
  }

  private void lock(long revision, String reason) {
    actions.requireCurrent("rbac.role.permissions");
    if (reason == null || reason.strip().length() < 2 || reason.length() > 200)
      invalid("请填写2至200字原因");
    organizations.lock();
    roles.lock();
    if (roles.revision() != revision) conflict();
  }

  private cn.aiplatform.authorization.internal.rbac.domain.Role validate(Target target) {
    if (target.type() == null
        || target.orgId() == null
        || target.roleId() == null
        || target.coverage() == null) invalid("组织、角色和覆盖方式必填");
    organizations.validateScopeAnchor(target.type() == OrgType.DEPARTMENT, target.orgId());
    var role = roles.find(target.roleId());
    if (role == null || role.kind() != RoleKind.CUSTOM || role.status() != RoleStatus.ENABLED)
      invalid("只可授予已启用的自定义角色");
    return role;
  }

  private OrganizationGrant existing(String id) {
    var n = store.find(id);
    if (n == null) throw new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "组织授权不存在");
    return n;
  }

  private void changed(String action, String id, String reason, Map<String, Object> details) {
    roles.advance();
    var fields = new java.util.HashMap<>(details);
    fields.put("reason", reason.strip());
    audit.record(AuditEvent.success("authorization", action, "ORG_ROLE_GRANT", id, fields));
  }

  private static void bounds(int page, int size) {
    if (page < 1 || size < 1 || size > 100) invalid("分页参数无效");
  }

  private static void invalid(String message) {
    throw new BusinessException(CommonCode.VALIDATION_ERROR, message);
  }

  private static void conflict() {
    throw new BusinessException(CommonCode.ETAG_MISMATCH, "授权配置已变化，请刷新");
  }

  private static String actor() {
    return org.springframework.security.core.context.SecurityContextHolder.getContext()
        .getAuthentication()
        .getName();
  }
}
