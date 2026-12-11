package cn.aiplatform.security.internal.infrastructure.web;

import cn.aiplatform.security.internal.domain.PlatformIdentity;
import cn.aiplatform.security.internal.domain.PlatformPrincipal;
import java.io.Serializable;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

/** 框架OIDC主体保留服务端退出所需Token，但平台响应只取最小身份。 */
public record LinkedOidcUser(PlatformPrincipal platform, OidcUser delegate)
    implements OidcUser, PlatformIdentity, Serializable {
  @Override
  public String getName() {
    return platform.getName();
  }

  @Override
  public Map<String, Object> getClaims() {
    return delegate.getClaims();
  }

  @Override
  public Map<String, Object> getAttributes() {
    return delegate.getAttributes();
  }

  @Override
  public OidcIdToken getIdToken() {
    return delegate.getIdToken();
  }

  @Override
  public OidcUserInfo getUserInfo() {
    return delegate.getUserInfo();
  }

  @Override
  public Collection<? extends GrantedAuthority> getAuthorities() {
    return List.of(new SimpleGrantedAuthority("BASIC_USER"));
  }

  @Override
  public String toString() {
    return "LinkedOidcUser[authAccountId=" + platform.authAccountId() + "]";
  }
}
