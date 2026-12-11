package cn.aiplatform.security.internal.infrastructure.web;

import cn.aiplatform.security.internal.application.OidcBindingService;
import cn.aiplatform.shared.error.BusinessException;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;

/** 默认OIDC验证后只映射显式绑定，不信任外部角色和邮箱。 */
@Component
public class PlatformOidcUserService extends OidcUserService {
  /** 已核验绑定与用户有效性。 */
  private final OidcBindingService bindings;

  public PlatformOidcUserService(OidcBindingService bindings) {
    this.bindings = bindings;
    setRetrieveUserInfo(request -> false);
  }

  @Override
  public OidcUser loadUser(OidcUserRequest request) throws OAuth2AuthenticationException {
    var verified = super.loadUser(request);
    try {
      return new LinkedOidcUser(
          bindings.resolve(verified.getIssuer().toString(), verified.getSubject()), verified);
    } catch (BusinessException e) {
      throw new OAuth2AuthenticationException(
          new OAuth2Error("platform_identity_not_bound"), "企业身份尚未关联或账号不可用");
    }
  }
}
