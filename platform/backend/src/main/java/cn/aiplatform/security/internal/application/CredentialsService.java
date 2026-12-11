package cn.aiplatform.security.internal.application;

import cn.aiplatform.security.application.port.BootstrapAccountStore;
import cn.aiplatform.security.internal.application.port.AccountStore;
import cn.aiplatform.security.internal.application.port.BindingStore;
import cn.aiplatform.security.internal.application.port.TicketStore;
import cn.aiplatform.security.internal.domain.AuthAccount;
import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.security.internal.domain.BindingState;
import cn.aiplatform.security.internal.domain.PasswordRules;
import cn.aiplatform.security.internal.domain.PasswordState;
import cn.aiplatform.security.internal.domain.SubjectKind;
import cn.aiplatform.security.internal.domain.TicketPurpose;
import cn.aiplatform.security.internal.domain.TicketState;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ContentDigest;
import cn.aiplatform.user.api.UserIdentity;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** 凭据读取与昂贵密码计算；真正写入委托独立事务Bean，避免自调用失效。 */
@Service
public class CredentialsService {
  /** 认证数据端口。 */
  private final AccountStore accounts;

  /** 票据摘要端口。 */
  private final TicketStore tickets;

  /** 显式SSO绑定。 */
  private final BindingStore bindings;

  /** 原引导凭据。 */
  private final BootstrapAccountStore bootstrap;

  /** 成熟密码编码器。 */
  private final PasswordEncoder encoder;

  /** 写事务协调。 */
  private final CredentialTransactions commands;

  /** 权威身份有效性。 */
  private final AuthAccounts identities;

  /** 固定站内外部地址。 */
  private final SecuritySettings settings;

  /** 当前密码验证复用登录失败窗口，避免重新认证成为无限猜测入口。 */
  private final LoginAttempts attempts;

  /** 用户存在性由用户模块公开契约判断。 */
  private final UserIdentity users;

  /** JDK密码学随机源。 */
  private final SecureRandom random = new SecureRandom();

  /** 统一动作检查；后台内部调用同样受限，不影响本人退出/票据消费等独立流程。 */
  private final cn.aiplatform.shared.security.ActionGuard actions;

  public CredentialsService(
      AccountStore accounts,
      TicketStore tickets,
      BindingStore bindings,
      BootstrapAccountStore bootstrap,
      PasswordEncoder encoder,
      CredentialTransactions commands,
      AuthAccounts identities,
      SecuritySettings settings,
      LoginAttempts attempts,
      UserIdentity users,
      cn.aiplatform.shared.security.ActionGuard actions) {
    this.actions = actions;
    this.accounts = accounts;
    this.tickets = tickets;
    this.bindings = bindings;
    this.bootstrap = bootstrap;
    this.encoder = encoder;
    this.commands = commands;
    this.identities = identities;
    this.settings = settings;
    this.attempts = attempts;
    this.users = users;
  }

  /**
   * 认证卡片，不返回哈希或票据摘要。
   *
   * @param userId 用户ID
   * @return 非秘密投影
   */
  public Map<String, Object> summary(String userId) {
    if (users.byId(userId) == null)
      throw new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "用户不存在");
    var account = accounts.bySubject(SubjectKind.USER, userId);
    var result = new LinkedHashMap<String, Object>();
    result.put("authenticationAvailable", true);
    result.put("version", account == null ? 0 : account.version());
    result.put("passwordState", account == null ? PasswordState.UNSET : account.passwordState());
    result.put("authAccountId", account == null ? null : account.id());
    var binding = account == null ? null : bindings.byAccount(account.id());
    boolean bound = binding != null && binding.state() == BindingState.ACTIVE;
    result.put("hasActiveSsoBinding", bound);
    result.put(
        "binding",
        binding == null
            ? null
            : Map.of(
                "subject",
                binding.subject(),
                "state",
                binding.state(),
                "issuer",
                binding.issuer(),
                "version",
                binding.version()));
    result.put(
        "localTemporarilyLocked",
        account != null
            && account.lockedUntil() != null
            && account.lockedUntil().isAfter(LocalDateTime.now(ZoneOffset.UTC)));
    result.put(
        "passwordChangedAt",
        account == null || account.passwordChangedAt() == null
            ? null
            : account.passwordChangedAt().toInstant(ZoneOffset.UTC).toString());
    var identity = account == null ? null : identities.identity(account);
    result.put(
        "canAuthenticate",
        identity != null
            && identity.active()
            && identity.organizationValid()
            && ((account.passwordState() == PasswordState.READY
                    && !Boolean.TRUE.equals(result.get("localTemporarilyLocked")))
                || (bound
                    && settings.getOidc().isEnabled()
                    && settings.getOidc().getIssuer().equals(binding.issuer()))));
    return result;
  }

  /**
   * 一次性返回设置链接，丢失后只能重新发放。
   *
   * @param userId 目标用户
   * @param version 管理版本
   * @param purpose 票据用途
   * @param reason 原因
   * @return 链接与过期时间
   */
  public Map<String, Object> issue(
      String userId, long version, TicketPurpose purpose, String reason) {
    actions.requireCurrent("auth.password.issue");
    byte[] value = new byte[32];
    random.nextBytes(value);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    var expiry = commands.issue(userId, version, purpose, reason, digest(token));
    return Map.of(
        "setupUrl",
        settings.getPublicBaseUrl() + "/#set-password?token=" + token,
        "expiresAt",
        expiry.toInstant(ZoneOffset.UTC).toString(),
        "version",
        version + 1);
  }

  /**
   * 持票设置，密码计算不持有组织结构锁。
   *
   * @param token 原始高熵票据
   * @param password 新密码
   * @param confirmation 确认密码
   */
  public void consume(String token, String password, String confirmation) {
    if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) throw invalidTicket();
    var ticket = tickets.byHash(digest(token));
    var account = ticket == null ? null : accounts.find(ticket.authAccountId());
    if (account == null
        || ticket.state() != TicketState.UNUSED
        || !ticket.expiresAt().isAfter(LocalDateTime.now(ZoneOffset.UTC))) throw invalidTicket();
    var identity = identities.identity(account);
    if (identity == null) throw invalidTicket();
    PasswordRules.validate(identity.username(), password, confirmation);
    String hash = encoder.encode(password);
    commands.consume(ticket.id(), account.id(), account.authEpoch(), hash);
  }

  /**
   * 本人改密，成功后所有本平台会话失效。
   *
   * @param currentPassword 当前密码
   * @param newPassword 新密码
   * @param confirmation 确认密码
   */
  public void change(String currentPassword, String newPassword, String confirmation) {
    var principal = AuthChecks.principal();
    var account = accounts.find(principal.authAccountId());
    if (!verifyCurrent(account, currentPassword))
      throw new BusinessException(CommonCode.AUTHENTICATION_FAILED, "当前密码不正确或本地凭据不可用");
    PasswordRules.validate(principal.username(), newPassword, confirmation);
    if (matches(account, newPassword))
      throw new BusinessException(AuthError.AUTH_PASSWORD_POLICY_VIOLATION, "新密码不能与当前密码相同");
    String encoded = encoder.encode(newPassword);
    commands.change(account.id(), account.authEpoch(), encoded);
  }

  /**
   * 当前密码重新认证，不产生前端可伪造的授权布尔值。
   *
   * @param currentPassword 当前身份域密码
   */
  public void reauthenticate(String currentPassword) {
    var p = AuthChecks.principal();
    if (!verifyCurrent(accounts.find(p.authAccountId()), currentPassword))
      throw new BusinessException(CommonCode.AUTHENTICATION_FAILED, "身份确认失败");
  }

  private boolean matches(AuthAccount account, String password) {
    if (account == null
        || account.passwordState() != PasswordState.READY
        || password == null
        || password.getBytes(StandardCharsets.UTF_8).length > 512) return false;
    String hash =
        account.subjectKind() == SubjectKind.BOOTSTRAP
            ? bootstrap.find(account.subjectId()).passwordHash()
            : account.passwordHash();
    if (hash == null) return false;
    if (hash.startsWith("$2")) hash = "{bcrypt}" + hash;
    return encoder.matches(password, hash);
  }

  /** 密码比较后以独立事务记录失败或清除计数，锁定期间即使密码正确也拒绝。 */
  private boolean verifyCurrent(AuthAccount account, String password) {
    return account != null && attempts.record(account, matches(account, password));
  }

  private byte[] digest(String token) {
    return HexFormat.of().parseHex(ContentDigest.sha256(token.getBytes(StandardCharsets.UTF_8)));
  }

  private BusinessException invalidTicket() {
    return new BusinessException(AuthError.AUTH_TICKET_INVALID, "设置链接已失效，请联系管理员重新获取");
  }
}
