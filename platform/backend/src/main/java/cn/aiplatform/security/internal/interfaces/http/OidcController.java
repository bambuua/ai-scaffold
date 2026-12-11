package cn.aiplatform.security.internal.interfaces.http;

import cn.aiplatform.security.contract.SecurityPermissions;
import cn.aiplatform.security.internal.application.AuthChecks;
import cn.aiplatform.security.internal.application.CredentialsService;
import cn.aiplatform.security.internal.application.OidcBindingService;
import cn.aiplatform.security.internal.application.SecuritySettings;
import cn.aiplatform.security.internal.application.SessionManager;
import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.security.ApiAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.oidc.web.logout.OidcClientInitiatedLogoutSuccessHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** OIDC绑定管理与受支持的企业退出；不提供动态Provider/secret写接口。 */
@RestController
public class OidcController {
  /** 显式身份绑定。 */
  private final OidcBindingService bindings;

  /** 非秘密认证摘要。 */
  private final CredentialsService credentials;

  /** 本地会话注销。 */
  private final SessionManager sessions;

  /** 可选提供方。 */
  private final ObjectProvider<ClientRegistrationRepository> clients;

  /** 固定返回地址。 */
  private final SecuritySettings settings;

  public OidcController(
      OidcBindingService bindings,
      CredentialsService credentials,
      SessionManager sessions,
      ObjectProvider<ClientRegistrationRepository> clients,
      SecuritySettings settings) {
    this.bindings = bindings;
    this.credentials = credentials;
    this.sessions = sessions;
    this.clients = clients;
    this.settings = settings;
  }

  /**
   * 绑定或恢复原企业身份。
   *
   * @param id 用户ID
   * @param input 版本/subject/原因
   * @param request 当前身份确认
   * @return 非秘密认证摘要
   */
  @PostMapping("/api/v1/users/{id}/oidc-binding")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = SecurityPermissions.AUTH_OIDC_BIND,
      name = "绑定或恢复原企业身份。")
  public Map<String, Object> bind(
      @PathVariable String id,
      @Valid @RequestBody BindingRequests.Bind input,
      HttpServletRequest request) {
    RecentAuthentication.require(request);
    bindings.bind(id, input.version(), input.subject(), input.reason());
    return credentials.summary(id);
  }

  /**
   * 撤销不解除历史身份保留。
   *
   * @param id 用户ID
   * @param input 版本/原因/锁出确认
   * @param request 当前身份确认
   * @return 非秘密摘要
   */
  @PostMapping("/api/v1/users/{id}/oidc-binding/revoke")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = SecurityPermissions.AUTH_OIDC_REVOKE,
      name = "撤销不解除历史身份保留。")
  public Map<String, Object> revoke(
      @PathVariable String id,
      @Valid @RequestBody BindingRequests.Revoke input,
      HttpServletRequest request) {
    RecentAuthentication.require(request);
    bindings.revoke(id, input.version(), input.reason(), input.confirmLockout());
    return credentials.summary(id);
  }

  /**
   * 先本地退出，再由框架构建可信企业退出跳转。
   *
   * @param request 当前请求
   * @param response 顶层导航响应
   * @throws java.io.IOException 客户端输出异常
   * @throws jakarta.servlet.ServletException 框架退出异常
   */
  @PostMapping("/api/v1/session/oidc-logout")
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "先本地退出，再由框架构建可信企业退出跳转。")
  public void logout(HttpServletRequest request, HttpServletResponse response)
      throws java.io.IOException, jakarta.servlet.ServletException {
    var principal = AuthChecks.principal();
    var repository = clients.getIfAvailable();
    if (repository == null
        || !"OIDC".equals(principal.loginMethod())
        || repository
                .findByRegistrationId("enterprise")
                .getProviderDetails()
                .getConfigurationMetadata()
                .get("end_session_endpoint")
            == null)
      throw new BusinessException(AuthError.AUTH_LOGIN_METHOD_UNAVAILABLE, "企业提供方未配置退出能力，请使用本平台退出");
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    var session = request.getSession(false);
    if (session != null) {
      sessions.logout(session.getId());
      session.invalidate();
    }
    SecurityContextHolder.clearContext();
    var handler = new OidcClientInitiatedLogoutSuccessHandler(repository);
    handler.setPostLogoutRedirectUri(settings.getPublicBaseUrl() + "/#login");
    handler.onLogoutSuccess(request, response, authentication);
  }
}
