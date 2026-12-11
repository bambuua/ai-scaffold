package cn.aiplatform.security.internal.application;

import cn.aiplatform.organization.api.OrganizationDirectory;
import cn.aiplatform.security.internal.application.port.AuthPolicyStore;
import cn.aiplatform.security.internal.application.port.RegistrationStore;
import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.security.internal.domain.RegistrationApplication;
import cn.aiplatform.security.internal.domain.RegistrationMode;
import cn.aiplatform.security.internal.domain.RegistrationState;
import cn.aiplatform.security.internal.domain.SubjectKind;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.web.PageResult;
import cn.aiplatform.user.api.UserIdentity;
import cn.aiplatform.user.api.UserProvisioning;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 审核申请与正式账号分离，审批复用F02规则并同事务提交。 */
@Service
public class RegistrationService {
  /** 申请存储。 */
  private final RegistrationStore store;

  /** 单行注册策略。 */
  private final AuthPolicyStore policy;

  /** 已有用户身份查询。 */
  private final UserIdentity users;

  /** 正式用户创建公开入口。 */
  private final UserProvisioning provisioning;

  /** 固定锁顺序的组织结构锁。 */
  private final OrganizationDirectory organizations;

  /** 认证元数据幂等创建。 */
  private final AuthAccounts accounts;

  /** 公共审计。 */
  private final AuditTrail audit;

  /** 统一动作检查；后台内部调用同样受限，不影响本人退出/票据消费等独立流程。 */
  private final cn.aiplatform.shared.security.ActionGuard actions;

  public RegistrationService(
      RegistrationStore store,
      AuthPolicyStore policy,
      UserIdentity users,
      UserProvisioning provisioning,
      OrganizationDirectory organizations,
      AuthAccounts accounts,
      AuditTrail audit,
      cn.aiplatform.shared.security.ActionGuard actions) {
    this.actions = actions;
    this.store = store;
    this.policy = policy;
    this.users = users;
    this.provisioning = provisioning;
    this.organizations = organizations;
    this.accounts = accounts;
    this.audit = audit;
  }

  /**
   * 匿名受理不返回账号可用性或申请ID。
   *
   * @param username 期望账号
   * @param name 姓名
   * @param email 联系邮箱
   * @param description 申请说明
   */
  @Transactional(rollbackFor = Exception.class)
  public void submit(String username, String name, String email, String description) {
    if (policy.lock().registrationMode() != RegistrationMode.APPROVAL)
      throw new BusinessException(AuthError.REGISTRATION_CLOSED, "当前未开放注册");
    String normalized = username.strip().toLowerCase(Locale.ROOT);
    if (!normalized.matches("[a-z][a-z0-9._-]{3,63}"))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "账号格式不正确");
    if (users.byUsername(normalized) != null || store.pending(normalized) != null) return;
    var now = LocalDateTime.now(ZoneOffset.UTC);
    var value =
        RegistrationApplication.builder()
            .id(UUID.randomUUID().toString())
            .username(normalized)
            .displayName(name.strip())
            .email(email.strip())
            .description(description.strip())
            .state(RegistrationState.PENDING)
            .pendingUsername(normalized)
            .createdAt(now)
            .updatedAt(now)
            .version(0)
            .build();
    store.insert(value);
    audit.record(
        AuditEvent.success(
            "security", "REGISTRATION_SUBMITTED", "REGISTRATION", value.id(), Map.of()));
  }

  /**
   * 审核列表数据库分页。
   *
   * @param keyword 筛选词
   * @param state 状态
   * @param number 页码
   * @param size 条数
   * @return 申请页
   */
  public PageResult<RegistrationApplication> page(
      String keyword, String state, int number, int size) {
    AuthChecks.page(number, size);
    if (keyword != null && keyword.length() > 100)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "关键词过长");
    if (state != null)
      try {
        RegistrationState.valueOf(state);
      } catch (IllegalArgumentException e) {
        throw new BusinessException(CommonCode.VALIDATION_ERROR, "申请状态无效");
      }
    return store.page(keyword, state, number, size);
  }

  /**
   * 获取申请详情。
   *
   * @param id 申请ID
   * @return 申请
   */
  public RegistrationApplication detail(String id) {
    var result = store.find(id);
    if (result == null) throw new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "申请不存在");
    return result;
  }

  /**
   * 审核通过，先结构锁再申请行，再创建用户；不能先开户后查处理状态。
   *
   * @param id 申请ID
   * @param version 读取版本
   * @param institutionId 唯一机构
   * @param departmentId 可空部门
   * @param reason 原因
   * @return 审核结果
   */
  @Transactional(rollbackFor = Exception.class)
  public RegistrationApplication approve(
      String id, long version, String institutionId, String departmentId, String reason) {
    actions.requireCurrent("auth.registration.approve");
    organizations.lock();
    var current = store.lock(id);
    pending(current, version);
    String why = AuthChecks.reason(reason);
    var userId =
        provisioning.create(
            current.username(),
            current.displayName(),
            institutionId,
            departmentId,
            current.email());
    accounts.ensure(SubjectKind.USER, userId);
    var now = LocalDateTime.now(ZoneOffset.UTC);
    var next =
        current.toBuilder()
            .state(RegistrationState.APPROVED)
            .pendingUsername(null)
            .userId(userId)
            .reviewedBy(AuthChecks.actor())
            .reviewReason(why)
            .reviewedAt(now)
            .updatedAt(now)
            .version(current.version() + 1)
            .build();
    store.save(next, version);
    audit.record(
        AuditEvent.success(
            "security",
            "REGISTRATION_APPROVED",
            "REGISTRATION",
            id,
            Map.of("reason", why, "userId", userId)));
    return next;
  }

  /**
   * 拒绝不创建任何正式账号。
   *
   * @param id 申请ID
   * @param version 读取版本
   * @param reason 原因
   * @return 审核结果
   */
  @Transactional(rollbackFor = Exception.class)
  public RegistrationApplication reject(String id, long version, String reason) {
    actions.requireCurrent("auth.registration.reject");
    var current = store.lock(id);
    pending(current, version);
    var why = AuthChecks.reason(reason);
    var now = LocalDateTime.now(ZoneOffset.UTC);
    var next =
        current.toBuilder()
            .state(RegistrationState.REJECTED)
            .pendingUsername(null)
            .reviewedBy(AuthChecks.actor())
            .reviewReason(why)
            .reviewedAt(now)
            .updatedAt(now)
            .version(current.version() + 1)
            .build();
    store.save(next, version);
    audit.record(
        AuditEvent.success(
            "security", "REGISTRATION_REJECTED", "REGISTRATION", id, Map.of("reason", why)));
    return next;
  }

  private void pending(RegistrationApplication current, long version) {
    if (current == null) throw new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "申请不存在");
    if (current.state() != RegistrationState.PENDING || current.version() != version)
      throw new BusinessException(AuthError.REGISTRATION_ALREADY_PROCESSED, "申请已处理或版本已变化，请刷新");
  }
}
