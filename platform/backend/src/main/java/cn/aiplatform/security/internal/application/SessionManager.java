package cn.aiplatform.security.internal.application;

import cn.aiplatform.security.internal.application.port.AccountStore;
import cn.aiplatform.security.internal.application.port.SessionDirectoryStore;
import cn.aiplatform.security.internal.application.port.SessionStorage;
import cn.aiplatform.security.internal.domain.AuthAccount;
import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.security.internal.domain.ManagedSession;
import cn.aiplatform.security.internal.domain.ManagedSessionState;
import cn.aiplatform.security.internal.domain.PlatformPrincipal;
import cn.aiplatform.security.internal.domain.SubjectKind;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.web.PageResult;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 会话目录、版本核验与撤销协调；真正Session由框架仓库存储。 */
@Service
public class SessionManager {
  /** 认证元数据权威行。 */
  private final AccountStore accounts;

  /** 短期管理目录。 */
  private final SessionDirectoryStore directory;

  /** 当前官方仓库适配。 */
  private final SessionStorage storage;

  /** 用户/组织身份核验。 */
  private final AuthAccounts identities;

  /** 当前仓库配置。 */
  private final SecuritySettings settings;

  /** 全平台公共审计。 */
  private final AuditTrail audit;

  /** 统一动作检查；后台内部调用同样受限，不影响本人退出/票据消费等独立流程。 */
  private final cn.aiplatform.shared.security.ActionGuard actions;

  public SessionManager(
      AccountStore accounts,
      SessionDirectoryStore directory,
      SessionStorage storage,
      AuthAccounts identities,
      SecuritySettings settings,
      AuditTrail audit,
      cn.aiplatform.shared.security.ActionGuard actions) {
    this.actions = actions;
    this.accounts = accounts;
    this.directory = directory;
    this.storage = storage;
    this.identities = identities;
    this.settings = settings;
    this.audit = audit;
  }

  /**
   * 在框架已经分配最终ID后登记，仅保存管理信息。
   *
   * @param principal 当前认证主体
   * @param repositoryId 框架最终ID
   * @param previousId 登录前ID，可空
   * @param ip 受控请求来源
   * @param userAgent 限长客户端自报信息
   * @return 非凭据管理ID
   */
  @Transactional(rollbackFor = Exception.class)
  public String register(
      PlatformPrincipal principal,
      String repositoryId,
      String previousId,
      String ip,
      String userAgent) {
    var now = now();
    if (!identities.valid(principal))
      throw new BusinessException(AuthError.AUTH_SESSION_EXPIRED, "身份已变化，请重新登录");
    if (previousId != null) {
      var previous = directory.byRepositoryId(previousId);
      if (previous != null && previous.state() == ManagedSessionState.ACTIVE)
        directory.save(ended(previous, "REAUTHENTICATED", false), previous.version());
    }
    var value =
        ManagedSession.builder()
            .id(UUID.randomUUID().toString())
            .authAccountId(principal.authAccountId())
            .repositorySessionId(repositoryId)
            .storeBackend(settings.getSession().getStore())
            .subjectKind(principal.subjectKind())
            .usernameSnapshot(principal.username())
            .displayNameSnapshot(principal.displayName())
            .loginMethod(principal.loginMethod())
            .loginIp(limit(ip, 45))
            .userAgent(limit(userAgent, 512))
            .authenticatedAt(
                LocalDateTime.ofInstant(
                    Instant.ofEpochMilli(principal.authenticatedAt()), ZoneOffset.UTC))
            .lastAccessAt(now)
            .idleExpiresAt(now.plusMinutes(30))
            .absoluteExpiresAt(now.plusHours(8))
            .authEpoch(principal.authEpoch())
            .userAccessVersion(principal.userAccessVersion())
            .state(ManagedSessionState.ACTIVE)
            .version(0)
            .build();
    directory.insert(value);
    audit.record(
        AuditEvent.success(
            "security",
            "LOGIN_SUCCESS",
            "AUTH_SESSION",
            value.id(),
            Map.of("loginMethod", principal.loginMethod())));
    return value.id();
  }

  /**
   * 每次受保护请求检查撤销目录与权威版本，不依赖过期事件。
   *
   * @param principal 登录快照
   * @param repositoryId 当前框架ID
   * @return 是否允许继续请求
   */
  @Transactional(rollbackFor = Exception.class)
  public boolean valid(PlatformPrincipal principal, String repositoryId) {
    var value = directory.byRepositoryId(repositoryId);
    if (value == null
        || value.state() != ManagedSessionState.ACTIVE
        || !value.authAccountId().equals(principal.authAccountId())) return false;
    var now = now();
    if (value.storeBackend() != settings.getSession().getStore()
        || !value.idleExpiresAt().isAfter(now)
        || !value.absoluteExpiresAt().isAfter(now)
        || !identities.valid(principal)) {
      directory.save(ended(value, "EXPIRED_OR_REVOKED", false), value.version());
      return false;
    }
    directory.touch(value.id(), now, now.plusMinutes(30));
    return true;
  }

  /**
   * 当前浏览器正常退出。
   *
   * @param repositoryId 仓库ID
   */
  @Transactional(rollbackFor = Exception.class)
  public void logout(String repositoryId) {
    var value = directory.byRepositoryId(repositoryId);
    if (value != null && value.state() == ManagedSessionState.ACTIVE) {
      directory.save(ended(value, "LOGOUT", false), value.version());
      audit.record(AuditEvent.success("security", "LOGOUT", "AUTH_SESSION", value.id(), Map.of()));
    }
  }

  /**
   * 已持有认证行时撤销旧目录，提交后清理仓库；失败不能复活目录。
   *
   * @param accountId 认证ID
   * @param reason 稳定原因
   * @return 撤销目录数
   */
  @Transactional(rollbackFor = Exception.class)
  public int invalidate(String accountId, String reason) {
    var values = directory.active(accountId);
    for (var value : values) directory.save(ended(value, reason, true), value.version());
    afterCommitDelete(values);
    return values.size();
  }

  /**
   * 管理员单会话强退，不影响其他设备。
   *
   * @param id 非凭据管理ID
   * @param version 管理版本
   * @param reason 人工原因
   * @param currentRepositoryId 当前浏览器ID
   * @param confirmSelf 当前会话显式确认
   */
  @Transactional(rollbackFor = Exception.class)
  public void forceOne(
      String id, long version, String reason, String currentRepositoryId, boolean confirmSelf) {
    actions.requireCurrent("auth.session.force");
    String why = AuthChecks.reason(reason);
    var initial = directory.find(id);
    if (initial == null) throw new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "会话目录不存在");
    var account = accounts.lock(initial.authAccountId());
    protectBootstrap(account);
    var value = directory.lock(id);
    if (value.state() != ManagedSessionState.ACTIVE) return;
    AuthChecks.version(version, value.version());
    if (value.repositorySessionId().equals(currentRepositoryId) && !confirmSelf)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "强退当前会话需要明确确认");
    directory.save(ended(value, "ADMIN_FORCE", true), value.version());
    audit.record(
        AuditEvent.success(
            "security",
            "SESSION_FORCE_LOGOUT",
            "AUTH_SESSION",
            value.id(),
            Map.of("scope", "ONE", "reason", why)));
    afterCommitDelete(List.of(value));
  }

  /**
   * 管理员账号全量强退，旧指令不能踢掉后来新登录。
   *
   * @param id 认证ID
   * @param version 认证管理版本
   * @param reason 人工原因
   * @param confirmSelf 是否确认自己的全部会话
   * @return 本次撤销数
   */
  @Transactional(rollbackFor = Exception.class)
  public int forceAll(String id, long version, String reason, boolean confirmSelf) {
    actions.requireCurrent("auth.session.force");
    var current = accounts.lock(id);
    if (current == null) throw new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "认证主体不存在");
    protectBootstrap(current);
    AuthChecks.version(version, current.version());
    if (id.equals(AuthChecks.principal().authAccountId()) && !confirmSelf)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "强退自己的全部会话需要明确确认");
    var next =
        current.toBuilder()
            .authEpoch(current.authEpoch() + 1)
            .version(current.version() + 1)
            .build();
    accounts.save(next, current.version());
    int count = invalidate(id, "ADMIN_FORCE_ALL");
    audit.record(
        AuditEvent.success(
            "security",
            "SESSION_FORCE_LOGOUT",
            "AUTH_ACCOUNT",
            id,
            Map.of(
                "scope", "ACCOUNT", "reason", AuthChecks.reason(reason), "sessionCount", count)));
    return count;
  }

  /** 本人退出全部设备，不能指定别人的ID。 */
  @Transactional(rollbackFor = Exception.class)
  public void logoutAll() {
    var principal = AuthChecks.principal();
    var current = accounts.lock(principal.authAccountId());
    accounts.save(
        current.toBuilder()
            .authEpoch(current.authEpoch() + 1)
            .version(current.version() + 1)
            .build(),
        current.version());
    invalidate(current.id(), "LOGOUT_ALL");
    audit.record(
        AuditEvent.success("security", "LOGOUT_ALL", "AUTH_ACCOUNT", current.id(), Map.of()));
  }

  /**
   * 管理目录数据库分页；单会话页再有界核对实际仓库。
   *
   * @param grouped 用户聚合视图
   * @param accountId 可空主体
   * @param keyword 关键词
   * @param kind 可空身份域
   * @param method 可空方式
   * @param ip 可空IP
   * @param pageNum 页码
   * @param pageSize 每页数量
   * @param currentRepositoryId 当前会话ID，仅用于当前标记
   * @return 不含会话凭据的目录页
   */
  public PageResult<Map<String, Object>> page(
      boolean grouped,
      String accountId,
      String keyword,
      String kind,
      String method,
      String ip,
      int pageNum,
      int pageSize,
      String currentRepositoryId) {
    AuthChecks.page(pageNum, pageSize);
    if (keyword != null && keyword.length() > 100)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "关键词最多100字");
    var page =
        directory.page(
            grouped,
            accountId,
            keyword,
            kind,
            method,
            ip,
            settings.getSession().getStore(),
            pageNum,
            pageSize);
    if (!grouped)
      for (var row : page.items()) {
        var value = directory.find(row.get("id").toString());
        row.put("current", value.repositorySessionId().equals(currentRepositoryId));
        var account = accounts.find(value.authAccountId());
        var identity = identities.identity(account);
        row.put(
            "verified",
            storage.exists(value.repositorySessionId())
                && identity != null
                && identity.active()
                && identity.organizationValid()
                && identity.accessVersion() == value.userAccessVersion());
      }
    return page;
  }

  private void protectBootstrap(AuthAccount target) {
    if (target.subjectKind() == SubjectKind.BOOTSTRAP
        && !target.id().equals(AuthChecks.principal().authAccountId()))
      throw new BusinessException(CommonCode.FORBIDDEN, "不能管理其他引导主体的会话");
  }

  private ManagedSession ended(ManagedSession value, String reason, boolean revoked) {
    return value.toBuilder()
        .state(revoked ? ManagedSessionState.REVOKED : ManagedSessionState.ENDED)
        .endReason(reason)
        .endedAt(now())
        .version(value.version() + 1)
        .build();
  }

  private void afterCommitDelete(List<ManagedSession> values) {
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            for (var value : values)
              try {
                storage.delete(value.repositorySessionId());
              } catch (RuntimeException ex) {
                org.slf4j.LoggerFactory.getLogger(SessionManager.class)
                    .warn("会话仓库清理待重试 managementId={}", value.id());
              }
          }
        });
  }

  private static LocalDateTime now() {
    return LocalDateTime.now(ZoneOffset.UTC);
  }

  private static String limit(String value, int max) {
    if (value == null) return null;
    return value.length() <= max ? value : value.substring(0, max);
  }
}
