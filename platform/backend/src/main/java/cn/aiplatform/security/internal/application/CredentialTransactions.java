package cn.aiplatform.security.internal.application;

import cn.aiplatform.organization.api.OrganizationDirectory;
import cn.aiplatform.security.application.port.BootstrapAccountStore;
import cn.aiplatform.security.internal.application.port.AccountStore;
import cn.aiplatform.security.internal.application.port.TicketStore;
import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.security.internal.domain.PasswordState;
import cn.aiplatform.security.internal.domain.PasswordTicket;
import cn.aiplatform.security.internal.domain.SubjectKind;
import cn.aiplatform.security.internal.domain.TicketPurpose;
import cn.aiplatform.security.internal.domain.TicketState;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 密码散列计算完成后才进入写事务，固定结构锁→认证行→票据的顺序。 */
@Service
@Transactional(rollbackFor = Exception.class)
public class CredentialTransactions {
  /** 认证权威存取。 */
  private final AccountStore accounts;

  /** 单次票据存取。 */
  private final TicketStore tickets;

  /** 原引导凭据。 */
  private final BootstrapAccountStore bootstrap;

  /** 组织结构锁及状态。 */
  private final OrganizationDirectory organizations;

  /** 当前用户业务有效性。 */
  private final AuthAccounts identities;

  /** 会话失效及提交后清理。 */
  private final SessionManager sessions;

  /** 公共审计。 */
  private final AuditTrail audit;

  public CredentialTransactions(
      AccountStore accounts,
      TicketStore tickets,
      BootstrapAccountStore bootstrap,
      OrganizationDirectory organizations,
      AuthAccounts identities,
      SessionManager sessions,
      AuditTrail audit) {
    this.accounts = accounts;
    this.tickets = tickets;
    this.bootstrap = bootstrap;
    this.organizations = organizations;
    this.identities = identities;
    this.sessions = sessions;
    this.audit = audit;
  }

  /**
   * 发放新票据，永远不保存明文。
   *
   * @param userId 用户ID
   * @param expected 认证版本，尚无元数据时0
   * @param purpose 初始或重置
   * @param reason 人工原因
   * @param digest 高熵票据摘要
   * @return 截止UTC时间
   */
  public LocalDateTime issue(
      String userId, long expected, TicketPurpose purpose, String reason, byte[] digest) {
    organizations.lock();
    var account = identities.ensure(SubjectKind.USER, userId);
    account = accounts.lock(account.id());
    AuthChecks.version(expected, account.version());
    var identity = identities.identity(account);
    if (!identity.active() || !identity.organizationValid())
      throw new BusinessException(AuthError.AUTH_LOGIN_METHOD_UNAVAILABLE, "用户或组织不可用，不能发放设置链接");
    if (purpose == TicketPurpose.INITIAL_PASSWORD && account.passwordState() != PasswordState.UNSET)
      throw new BusinessException(AuthError.AUTH_LOGIN_METHOD_UNAVAILABLE, "已有本地凭据，请明确选择重置");
    if (purpose == TicketPurpose.RESET_PASSWORD && account.passwordState() == PasswordState.UNSET)
      throw new BusinessException(AuthError.AUTH_LOGIN_METHOD_UNAVAILABLE, "尚未建立本地密码，请选择首次设置");
    var now = LocalDateTime.now(ZoneOffset.UTC);
    var next = account.toBuilder().version(account.version() + 1).build();
    if (purpose == TicketPurpose.RESET_PASSWORD) {
      next =
          next.toBuilder()
              .passwordState(PasswordState.RESET_REQUIRED)
              .authEpoch(account.authEpoch() + 1)
              .build();
      sessions.invalidate(account.id(), "PASSWORD_RESET_ISSUED");
    }
    accounts.save(next, account.version());
    tickets.revokeUnused(account.id());
    var expiry = now.plusHours(2);
    tickets.insert(
        PasswordTicket.builder()
            .id(UUID.randomUUID().toString())
            .authAccountId(account.id())
            .purpose(purpose)
            .tokenHash(digest)
            .state(TicketState.UNUSED)
            .authEpoch(next.authEpoch())
            .expiresAt(expiry)
            .issuedBy(AuthChecks.actor())
            .reason(AuthChecks.reason(reason))
            .version(0)
            .build());
    audit.record(
        AuditEvent.success(
            "security",
            purpose == TicketPurpose.INITIAL_PASSWORD
                ? "PASSWORD_SETUP_ISSUED"
                : "PASSWORD_RESET_ISSUED",
            "AUTH_ACCOUNT",
            account.id(),
            Map.of("reason", AuthChecks.reason(reason))));
    return expiry;
  }

  /**
   * 原子消费，密码计算前后凭据版本不一致时拒绝。
   *
   * @param ticketId 票据ID
   * @param accountId 认证ID
   * @param expectedEpoch 计算前版本
   * @param encoded 编码后的密码
   */
  public void consume(String ticketId, String accountId, long expectedEpoch, String encoded) {
    organizations.lock();
    var account = accounts.lock(accountId);
    var ticket = tickets.lock(ticketId);
    var now = LocalDateTime.now(ZoneOffset.UTC);
    if (account == null
        || ticket == null
        || ticket.state() != TicketState.UNUSED
        || !ticket.expiresAt().isAfter(now)
        || ticket.authEpoch() != account.authEpoch()
        || account.authEpoch() != expectedEpoch) throw invalidTicket();
    var identity = identities.identity(account);
    if (identity == null || !identity.active() || !identity.organizationValid())
      throw invalidTicket();
    accounts.save(
        account.toBuilder()
            .passwordHash(encoded)
            .passwordState(PasswordState.READY)
            .passwordChangedAt(now)
            .failedCount(0)
            .lockedUntil(null)
            .failureWindowStarted(null)
            .authEpoch(account.authEpoch() + 1)
            .version(account.version() + 1)
            .build(),
        account.version());
    tickets.save(
        ticket.toBuilder()
            .state(TicketState.USED)
            .consumedAt(now)
            .version(ticket.version() + 1)
            .build(),
        ticket.version());
    tickets.revokeUnused(account.id());
    sessions.invalidate(account.id(), "PASSWORD_SET");
    audit.record(
        AuditEvent.success(
            "security",
            "PASSWORD_SET",
            "AUTH_ACCOUNT",
            account.id(),
            Map.of("purpose", ticket.purpose())));
  }

  /**
   * 本人改密，原引导表或普通凭据二选一写入。
   *
   * @param accountId 本人认证ID
   * @param expectedEpoch 验证旧密码时的版本
   * @param encoded 新密码编码
   */
  public void change(String accountId, long expectedEpoch, String encoded) {
    organizations.lock();
    var account = accounts.lock(accountId);
    if (account == null || account.authEpoch() != expectedEpoch)
      throw new BusinessException(AuthError.AUTH_VERSION_CONFLICT, "凭据已变化，请重新登录");
    var identity = identities.identity(account);
    if (identity == null || !identity.active() || !identity.organizationValid())
      throw new BusinessException(AuthError.AUTH_SESSION_EXPIRED, "账号已不可用");
    var next =
        account.toBuilder()
            .passwordState(PasswordState.READY)
            .passwordChangedAt(LocalDateTime.now(ZoneOffset.UTC))
            .authEpoch(account.authEpoch() + 1)
            .failedCount(0)
            .lockedUntil(null)
            .failureWindowStarted(null)
            .version(account.version() + 1)
            .build();
    if (account.subjectKind() == SubjectKind.BOOTSTRAP)
      bootstrap.changePassword(account.subjectId(), encoded);
    else next = next.toBuilder().passwordHash(encoded).build();
    accounts.save(next, account.version());
    tickets.revokeUnused(account.id());
    sessions.invalidate(account.id(), "PASSWORD_CHANGED");
    audit.record(
        AuditEvent.success("security", "PASSWORD_CHANGED", "AUTH_ACCOUNT", account.id(), Map.of()));
  }

  private BusinessException invalidTicket() {
    return new BusinessException(AuthError.AUTH_TICKET_INVALID, "设置链接已失效，请联系管理员重新获取");
  }
}
