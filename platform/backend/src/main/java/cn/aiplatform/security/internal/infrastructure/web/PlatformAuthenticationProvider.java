package cn.aiplatform.security.internal.infrastructure.web;

import cn.aiplatform.security.application.port.BootstrapAccountStore;
import cn.aiplatform.security.internal.application.AuthAccounts;
import cn.aiplatform.security.internal.application.LoginAttempts;
import cn.aiplatform.security.internal.domain.PasswordState;
import cn.aiplatform.security.internal.domain.SubjectKind;
import cn.aiplatform.shared.error.BusinessException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** 框架Provider薄适配：严格分域、成熟编码器、权威身份与失败窗口。 */
@Component
public class PlatformAuthenticationProvider implements AuthenticationProvider {
  /** 权威身份关联。 */
  private final AuthAccounts accounts;

  /** 原引导凭据存取。 */
  private final BootstrapAccountStore bootstrap;

  /** 框架密码编码器。 */
  private final PasswordEncoder encoder;

  /** 原子计数与失败审计。 */
  private final LoginAttempts attempts;

  /** 未知账号匹配固定虚拟哈希，避免明显无计算分支。 */
  private final String dummy;

  public PlatformAuthenticationProvider(
      AuthAccounts accounts,
      BootstrapAccountStore bootstrap,
      PasswordEncoder encoder,
      LoginAttempts attempts) {
    this.accounts = accounts;
    this.bootstrap = bootstrap;
    this.encoder = encoder;
    this.attempts = attempts;
    this.dummy = encoder.encode(UUID.randomUUID().toString());
  }

  @Override
  public Authentication authenticate(Authentication authentication) {
    String identifier = authentication.getName();
    String password =
        authentication.getCredentials() == null ? "" : authentication.getCredentials().toString();
    int split = identifier.indexOf(':');
    if (split < 1
        || password.isEmpty()
        || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 512)
      throw new InvalidLoginInput();
    String realm = identifier.substring(0, split);
    if (!"USER".equals(realm) && !"BOOTSTRAP".equals(realm)) throw new InvalidLoginInput();
    String inputUsername = identifier.substring(split + 1);
    if (inputUsername.isBlank()
        || inputUsername.length() > 128
        || ("USER".equals(realm)
            && !inputUsername.strip().toLowerCase(Locale.ROOT).matches("[a-z][a-z0-9._-]{3,63}")))
      throw new InvalidLoginInput();
    try {
      var kind = SubjectKind.valueOf(identifier.substring(0, split));
      String username = identifier.substring(split + 1);
      if (username.isBlank() || username.length() > 128) throw new BadCredentialsException("认证失败");
      var account = accounts.loginAccount(kind, username);
      var identity = accounts.identity(account);
      String hash = account == null ? null : account.passwordHash();
      if (account != null && kind == SubjectKind.BOOTSTRAP) {
        hash = bootstrap.find(account.subjectId()).passwordHash();
        if (hash.startsWith("$2")) hash = "{bcrypt}" + hash;
      }
      boolean usable =
          account != null
              && account.passwordState() == PasswordState.READY
              && identity != null
              && identity.active()
              && identity.organizationValid();
      boolean matched = encoder.matches(password, usable && hash != null ? hash : dummy);
      if (account == null || !attempts.record(account, usable && matched))
        throw new BadCredentialsException("认证失败");
      var principal = accounts.principal(account, "LOCAL_PASSWORD");
      return UsernamePasswordAuthenticationToken.authenticated(
          principal,
          null,
          List.of(
              new SimpleGrantedAuthority(
                  kind == SubjectKind.BOOTSTRAP ? "ORG_ADMIN" : "BASIC_USER")));
    } catch (BadCredentialsException e) {
      throw e;
    } catch (BusinessException | IllegalArgumentException e) {
      throw new BadCredentialsException("认证失败");
    } catch (RuntimeException e) {
      throw new AuthenticationServiceException("认证服务暂不可用", e);
    }
  }

  @Override
  public boolean supports(Class<?> type) {
    return UsernamePasswordAuthenticationToken.class.isAssignableFrom(type);
  }
}
