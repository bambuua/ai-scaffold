package cn.aiplatform.security.internal.application;

import cn.aiplatform.security.application.port.BootstrapAccountStore;
import cn.aiplatform.security.internal.application.port.AccountStore;
import cn.aiplatform.security.internal.application.port.BindingStore;
import cn.aiplatform.security.internal.domain.AuthAccount;
import cn.aiplatform.security.internal.domain.BindingState;
import cn.aiplatform.security.internal.domain.PasswordState;
import cn.aiplatform.security.internal.domain.PlatformPrincipal;
import cn.aiplatform.security.internal.domain.SubjectKind;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.user.api.UserIdentity;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 认证身份关联，业务组织/状态始终由用户公开契约提供。 */
@Service
public class AuthAccounts {
  /** 认证元数据端口。 */
  private final AccountStore store;

  /** 用户权威身份。 */
  private final UserIdentity users;

  /** 原引导凭据端口。 */
  private final BootstrapAccountStore bootstrap;

  /** OIDC会话继续访问时仍核对当前可信配置与绑定。 */
  private final BindingStore bindings;

  /** 当前部署允许的认证方式。 */
  private final SecuritySettings settings;

  public AuthAccounts(
      AccountStore store,
      UserIdentity users,
      BootstrapAccountStore bootstrap,
      BindingStore bindings,
      SecuritySettings settings) {
    this.store = store;
    this.users = users;
    this.bootstrap = bootstrap;
    this.bindings = bindings;
    this.settings = settings;
  }

  /**
   * 根据真实业务身份幂等建立认证元数据。
   *
   * @param kind 域
   * @param subjectId 业务ID
   * @return 认证元数据
   */
  @Transactional(rollbackFor = Exception.class)
  public AuthAccount ensure(SubjectKind kind, String subjectId) {
    if (kind == SubjectKind.BOOTSTRAP) {
      if (bootstrap.find(subjectId) == null)
        throw new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "认证主体不存在");
    } else if (users.byId(subjectId) == null)
      throw new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "用户不存在");
    return store.ensure(
        kind, subjectId, kind == SubjectKind.BOOTSTRAP ? PasswordState.READY : PasswordState.UNSET);
  }

  /**
   * 读取不含凭据的业务身份快照。
   *
   * @param account 认证关联
   * @return 当前身份或空
   */
  public UserIdentity.Snapshot identity(AuthAccount account) {
    if (account == null) return null;
    if (account.subjectKind() == SubjectKind.USER) return users.byId(account.subjectId());
    var value = bootstrap.find(account.subjectId());
    return value == null
        ? null
        : new UserIdentity.Snapshot(null, value.username(), "引导管理员", null, null, -1, true, true);
  }

  /**
   * 按公开登录域定位元数据，绝不跨域回退。
   *
   * @param kind 域
   * @param username 输入账号
   * @return 认证记录或空
   */
  public AuthAccount loginAccount(SubjectKind kind, String username) {
    if (kind == SubjectKind.BOOTSTRAP)
      return bootstrap.find(username) == null ? null : ensure(kind, username);
    var user = users.byUsername(username.strip().toLowerCase(Locale.ROOT));
    return user == null ? null : store.bySubject(kind, user.id());
  }

  /**
   * 当前身份及版本是否仍有效。
   *
   * @param principal 登录快照
   * @return 是否有效
   */
  public boolean valid(PlatformPrincipal principal) {
    var current = store.find(principal.authAccountId());
    if (current == null || current.authEpoch() != principal.authEpoch()) return false;
    if ("OIDC".equals(principal.loginMethod())) {
      var binding = bindings.byAccount(current.id());
      if (!settings.getOidc().isEnabled()
          || binding == null
          || binding.state() != BindingState.ACTIVE
          || !settings.getOidc().getIssuer().equals(binding.issuer())) return false;
    }
    var identity = identity(current);
    return identity != null
        && identity.active()
        && identity.organizationValid()
        && identity.accessVersion() == principal.userAccessVersion();
  }

  /**
   * 为框架建立最小主体。
   *
   * @param account 元数据
   * @param method 登录方式
   * @return 当前有效主体
   */
  public PlatformPrincipal principal(AuthAccount account, String method) {
    var identity = identity(account);
    if (identity == null || !identity.active() || !identity.organizationValid())
      throw new BusinessException(CommonCode.AUTHENTICATION_FAILED, "账号暂不可用");
    return new PlatformPrincipal(
        account.id(),
        account.subjectKind(),
        identity.id(),
        identity.username(),
        identity.displayName(),
        account.authEpoch(),
        identity.accessVersion(),
        System.currentTimeMillis(),
        method);
  }
}
