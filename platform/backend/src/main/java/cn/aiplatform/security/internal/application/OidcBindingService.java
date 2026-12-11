package cn.aiplatform.security.internal.application;

import cn.aiplatform.organization.api.OrganizationDirectory;
import cn.aiplatform.security.internal.application.port.AccountStore;
import cn.aiplatform.security.internal.application.port.BindingStore;
import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.security.internal.domain.BindingState;
import cn.aiplatform.security.internal.domain.IdentityBinding;
import cn.aiplatform.security.internal.domain.PasswordState;
import cn.aiplatform.security.internal.domain.PlatformPrincipal;
import cn.aiplatform.security.internal.domain.SubjectKind;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 仅信任显式绑定的issuer/sub，不按邮箱、姓名或外部角色合并身份。 */
@Service
public class OidcBindingService {
  /** 认证元数据。 */
  private final AccountStore accounts;

  /** 唯一外部身份绑定。 */
  private final BindingStore bindings;

  /** 业务状态与元数据关联。 */
  private final AuthAccounts identities;

  /** 组织结构锁。 */
  private final OrganizationDirectory organizations;

  /** 提交后撤销旧会话。 */
  private final SessionManager sessions;

  /** 受控提供方配置。 */
  private final SecuritySettings settings;

  /** 公共审计。 */
  private final AuditTrail audit;

  /** 统一动作检查；后台内部调用同样受限，不影响本人退出/票据消费等独立流程。 */
  private final cn.aiplatform.shared.security.ActionGuard actions;

  public OidcBindingService(
      AccountStore accounts,
      BindingStore bindings,
      AuthAccounts identities,
      OrganizationDirectory organizations,
      SessionManager sessions,
      SecuritySettings settings,
      AuditTrail audit,
      cn.aiplatform.shared.security.ActionGuard actions) {
    this.actions = actions;
    this.accounts = accounts;
    this.bindings = bindings;
    this.identities = identities;
    this.organizations = organizations;
    this.sessions = sessions;
    this.settings = settings;
    this.audit = audit;
  }

  /**
   * 管理员预绑定或恢复原有同一绑定。
   *
   * @param userId 业务用户
   * @param version 认证版本
   * @param subject 已核验企业主体
   * @param reason 原因
   * @return 当前绑定
   */
  @Transactional(rollbackFor = Exception.class)
  public IdentityBinding bind(String userId, long version, String subject, String reason) {
    actions.requireCurrent("auth.oidc.bind");
    if (!settings.getOidc().isEnabled())
      throw new BusinessException(AuthError.AUTH_LOGIN_METHOD_UNAVAILABLE, "企业登录尚未启用");
    String why = AuthChecks.reason(reason);
    if (subject == null || subject.isBlank() || subject.length() > 255)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "企业主体不能为空或超过255字符");
    organizations.lock();
    var account = identities.ensure(SubjectKind.USER, userId);
    account = accounts.lock(account.id());
    AuthChecks.version(version, account.version());
    var identity = identities.identity(account);
    if (!identity.active() || !identity.organizationValid())
      throw new BusinessException(AuthError.AUTH_LOGIN_METHOD_UNAVAILABLE, "用户或组织不可用");
    var external = bindings.bySubject("enterprise", subject);
    var existing = bindings.byAccount(account.id());
    String issuer = settings.getOidc().getIssuer();
    if ((external != null && !external.authAccountId().equals(account.id()))
        || (existing != null
            && (!existing.subject().equals(subject) || !existing.issuer().equals(issuer))))
      throw new BusinessException(AuthError.AUTH_IDENTITY_BINDING_CONFLICT, "该企业身份已绑定或不能更改既有外部身份");
    if (existing != null && existing.state() == BindingState.ACTIVE) return existing;
    var now = LocalDateTime.now(ZoneOffset.UTC);
    var value =
        existing == null
            ? IdentityBinding.builder()
                .id(UUID.randomUUID().toString())
                .authAccountId(account.id())
                .providerKey("enterprise")
                .issuer(issuer)
                .subject(subject)
                .state(BindingState.ACTIVE)
                .reason(why)
                .createdBy(AuthChecks.actor())
                .createdAt(now)
                .version(0)
                .build()
            : existing.toBuilder()
                .state(BindingState.ACTIVE)
                .reason(why)
                .revokedAt(null)
                .revokedBy(null)
                .version(existing.version() + 1)
                .build();
    if (existing == null) bindings.insert(value);
    else bindings.save(value, existing.version());
    accounts.save(
        account.toBuilder()
            .authEpoch(account.authEpoch() + 1)
            .version(account.version() + 1)
            .build(),
        account.version());
    sessions.invalidate(account.id(), "OIDC_BOUND");
    audit.record(
        AuditEvent.success(
            "security",
            "OIDC_BOUND",
            "AUTH_ACCOUNT",
            account.id(),
            Map.of("bindingId", value.id(), "reason", why)));
    return value;
  }

  /**
   * 撤销绑定不转移外部身份，必要时确认暂时无法登录。
   *
   * @param userId 业务用户
   * @param version 认证版本
   * @param reason 原因
   * @param confirmLockout 是否确认无其他可用方式
   */
  @Transactional(rollbackFor = Exception.class)
  public void revoke(String userId, long version, String reason, boolean confirmLockout) {
    actions.requireCurrent("auth.oidc.revoke");
    organizations.lock();
    var initial = accounts.bySubject(SubjectKind.USER, userId);
    if (initial == null)
      throw new BusinessException(AuthError.AUTH_LOGIN_METHOD_UNAVAILABLE, "尚未绑定企业身份");
    var account = accounts.lock(initial.id());
    AuthChecks.version(version, account.version());
    var binding = bindings.byAccount(account.id());
    if (binding == null || binding.state() == BindingState.REVOKED) return;
    boolean passwordReady =
        account.passwordState() == PasswordState.READY
            && (account.lockedUntil() == null
                || !account.lockedUntil().isAfter(LocalDateTime.now(ZoneOffset.UTC)));
    if (!passwordReady && !confirmLockout)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "该用户将暂时无法登录，需要明确确认");
    bindings.save(
        binding.toBuilder()
            .state(BindingState.REVOKED)
            .reason(AuthChecks.reason(reason))
            .revokedAt(LocalDateTime.now(ZoneOffset.UTC))
            .revokedBy(AuthChecks.actor())
            .version(binding.version() + 1)
            .build(),
        binding.version());
    accounts.save(
        account.toBuilder()
            .authEpoch(account.authEpoch() + 1)
            .version(account.version() + 1)
            .build(),
        account.version());
    sessions.invalidate(account.id(), "OIDC_REVOKED");
    audit.record(
        AuditEvent.success(
            "security",
            "OIDC_REVOKED",
            "AUTH_ACCOUNT",
            account.id(),
            Map.of("reason", AuthChecks.reason(reason))));
  }

  /**
   * 仅在框架完整验证IdToken后映射外部身份。
   *
   * @param issuer 已验证发行者
   * @param subject 已验证外部主体
   * @return 普通平台身份，绝不返回管理员
   */
  public PlatformPrincipal resolve(String issuer, String subject) {
    if (!settings.getOidc().isEnabled() || !settings.getOidc().getIssuer().equals(issuer))
      throw new BusinessException(AuthError.AUTH_LOGIN_METHOD_UNAVAILABLE, "企业身份提供方不可用");
    var binding = bindings.bySubject("enterprise", subject);
    if (binding == null
        || binding.state() != BindingState.ACTIVE
        || !issuer.equals(binding.issuer()))
      throw new BusinessException(AuthError.AUTH_LOGIN_METHOD_UNAVAILABLE, "企业身份尚未关联平台账号，请联系管理员");
    var account = accounts.find(binding.authAccountId());
    if (account == null || account.subjectKind() != SubjectKind.USER)
      throw new BusinessException(AuthError.AUTH_LOGIN_METHOD_UNAVAILABLE, "企业身份不可用");
    return identities.principal(account, "OIDC");
  }
}
