package cn.aiplatform.user.internal.application;

import cn.aiplatform.organization.api.OrganizationDirectory;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.user.internal.domain.UserAccount;
import cn.aiplatform.user.internal.domain.UserAction;
import cn.aiplatform.user.internal.domain.UserError;
import cn.aiplatform.user.internal.domain.UserProfile;
import cn.aiplatform.user.internal.domain.UserStatus;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 用户写用例：统一结构锁顺序、生命周期、版本与同事务历史/审计/事件。 */
@Service
@Transactional(rollbackFor = Exception.class)
public class UserCommands {
  /** 用户存储端口。 */
  private final UserStore store;

  /** 组织公开校验及锁契约。 */
  private final OrganizationDirectory organizations;

  /** 全平台公共审计。 */
  private final AuditTrail audit;

  /** 发布公开的访问版本变化，不让用户模块反向依赖认证内部实现。 */
  private final org.springframework.context.ApplicationEventPublisher events;

  /** 统一动作权威；内部调用同样经过检查，不把Controller当作唯一授权边界。 */
  private final cn.aiplatform.shared.security.ActionGuard actions;

  public UserCommands(
      UserStore store,
      OrganizationDirectory organizations,
      AuditTrail audit,
      org.springframework.context.ApplicationEventPublisher events,
      cn.aiplatform.shared.security.ActionGuard actions) {
    this.actions = actions;
    this.store = store;
    this.organizations = organizations;
    this.audit = audit;
    this.events = events;
  }

  /**
   * 新建用户，不建立登录凭据。
   *
   * @param username 原始账号
   * @param institutionId 机构
   * @param departmentId 可空部门
   * @param profile 资料
   * @return 权威新快照
   */
  public UserAccount create(
      String username, String institutionId, String departmentId, UserProfile profile) {
    actions.requireCurrent("user.create");
    organizations.lock();
    String normalized = username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
    if (!normalized.matches("[a-z][a-z0-9._-]{3,63}"))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "账号须以字母开头，4至64位字母、数字、点、下划线或连字符");
    validateOrganization(institutionId, departmentId);
    var p = profile(profile);
    var a =
        new UserAccount(
            UUID.randomUUID().toString(),
            normalized,
            p.displayName(),
            institutionId,
            departmentId,
            p.employeeNo(),
            p.email(),
            p.phone(),
            p.description(),
            UserStatus.ACTIVE,
            null,
            actor(),
            actor(),
            null,
            0L,
            null,
            null,
            0L);
    store.insert(a);
    store.history(null, a, "创建用户");
    record(null, a, UserAction.CREATED, null);
    return store.find(a.id());
  }

  /**
   * 只修改资料，禁止通过此入口修改身份或归属。
   *
   * @param id 用户ID
   * @param expected 读取版本
   * @param profile 资料
   * @return 更新后的快照
   */
  public UserAccount update(String id, long expected, UserProfile profile) {
    actions.requireCurrent("user.update");
    organizations.lock();
    var old = current(id, expected);
    editable(old);
    var p = profile(profile);
    var next =
        copy(old, p, old.institutionId(), old.departmentId(), old.status(), old.statusReason());
    save(old, next, UserAction.PROFILE_UPDATED, null);
    return store.find(id);
  }

  /**
   * 原子调整唯一组织归属，不迁移工程或资产。
   *
   * @param id 用户ID
   * @param expected 读取版本
   * @param institutionId 目标机构
   * @param departmentId 可空目标部门
   * @param reason 操作原因
   * @return 更新后快照
   */
  public UserAccount move(
      String id, long expected, String institutionId, String departmentId, String reason) {
    actions.requireCurrent("user.organization.change");
    organizations.lock();
    var old = current(id, expected);
    editable(old);
    String why = requiredReason(reason);
    validateOrganization(institutionId, departmentId);
    if (Objects.equals(old.institutionId(), institutionId)
        && Objects.equals(old.departmentId(), departmentId)) return old;
    var next =
        copy(old, profileOf(old), institutionId, departmentId, old.status(), old.statusReason());
    store.update(next, expected);
    store.history(old, next, why);
    record(old, next, UserAction.ORGANIZATION_CHANGED, why);
    return store.find(id);
  }

  /**
   * 生命周期变更；注销终态，重复同状态不重复写审计。
   *
   * @param id 用户ID
   * @param expected 读取版本
   * @param target 目标状态
   * @param reason 停用/注销必填原因
   * @param confirmUsername 注销时确认账号
   * @return 权威结果
   */
  public UserAccount state(
      String id, long expected, UserStatus target, String reason, String confirmUsername) {
    actions.requireCurrent("user.status");
    organizations.lock();
    var old = current(id, expected);
    if (target == UserStatus.CLOSED && !old.username().equals(confirmUsername))
      throw new BusinessException(UserError.USER_CONFIRMATION_MISMATCH, "确认账号与目标账号不一致");
    String why = target == UserStatus.ACTIVE ? null : requiredReason(reason);
    if (old.status() == target) return old;
    editable(old);
    if (target == UserStatus.ACTIVE) validateOrganization(old.institutionId(), old.departmentId());
    var next = copy(old, profileOf(old), old.institutionId(), old.departmentId(), target, why);
    save(
        old,
        next,
        target == UserStatus.ACTIVE
            ? UserAction.ENABLED
            : target == UserStatus.DISABLED ? UserAction.DISABLED : UserAction.CLOSED,
        why);
    return store.find(id);
  }

  private UserAccount current(String id, long version) {
    var value = store.find(id);
    if (value == null) throw new BusinessException(UserError.USER_NOT_FOUND, "用户不存在");
    if (value.version() != version)
      throw new BusinessException(UserError.USER_VERSION_CONFLICT, "资料已变化，请刷新");
    return value;
  }

  private void editable(UserAccount account) {
    if (account.status() == UserStatus.CLOSED)
      throw new BusinessException(UserError.USER_STATE_CONFLICT, "用户已注销，不可修改或恢复");
  }

  private void validateOrganization(String institutionId, String departmentId) {
    try {
      organizations.validateAssignment(institutionId, departmentId);
    } catch (BusinessException e) {
      throw new BusinessException(UserError.USER_ORGANIZATION_INVALID, e.getMessage());
    }
  }

  private UserProfile profile(UserProfile p) {
    return new UserProfile(
        required(p.displayName(), 100),
        optional(p.employeeNo(), 64),
        optional(p.email(), 254),
        optional(p.phone(), 32),
        optional(p.description(), 500));
  }

  private String requiredReason(String reason) {
    return required(reason, 500);
  }

  private String required(String value, int max) {
    var result = optional(value, max);
    if (result == null) throw new BusinessException(CommonCode.VALIDATION_ERROR, "必填字段不能为空");
    return result;
  }

  private String optional(String value, int max) {
    if (value == null || value.isBlank()) return null;
    String result = value.strip();
    if (result.length() > max) throw new BusinessException(CommonCode.VALIDATION_ERROR, "字段超过允许长度");
    return result;
  }

  private String actor() {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    return authentication == null ? "system" : authentication.getName();
  }

  private UserProfile profileOf(UserAccount a) {
    return new UserProfile(a.displayName(), a.employeeNo(), a.email(), a.phone(), a.description());
  }

  private UserAccount copy(
      UserAccount a,
      UserProfile p,
      String institution,
      String department,
      UserStatus status,
      String reason) {
    return new UserAccount(
        a.id(),
        a.username(),
        p.displayName(),
        institution,
        department,
        p.employeeNo(),
        p.email(),
        p.phone(),
        p.description(),
        status,
        reason,
        a.createdBy(),
        actor(),
        status == UserStatus.CLOSED ? LocalDateTime.now(ZoneOffset.UTC) : a.closedAt(),
        a.version() + 1,
        a.createdAt(),
        a.updatedAt(),
        a.accessVersion()
            + ((!Objects.equals(a.institutionId(), institution)
                    || !Objects.equals(a.departmentId(), department)
                    || a.status() != status)
                ? 1
                : 0));
  }

  private void save(UserAccount old, UserAccount next, UserAction action, String reason) {
    store.update(next, old.version());
    record(old, next, action, reason);
  }

  private void record(UserAccount old, UserAccount next, UserAction action, String reason) {
    var details = new LinkedHashMap<String, Object>();
    details.put("before", old);
    details.put("after", next);
    details.put("reason", reason);
    audit.record(AuditEvent.success("user", action.eventName(), "USER", next.id(), details));
    store.event(next, action, old);
    if (old != null && old.accessVersion() != next.accessVersion())
      events.publishEvent(
          new cn.aiplatform.user.api.UserAccessChanged(next.id(), next.accessVersion()));
  }
}
