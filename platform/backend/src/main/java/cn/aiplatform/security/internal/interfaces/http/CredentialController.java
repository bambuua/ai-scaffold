package cn.aiplatform.security.internal.interfaces.http;

import cn.aiplatform.organization.api.OrganizationDirectory;
import cn.aiplatform.security.contract.SecurityPermissions;
import cn.aiplatform.security.internal.application.AuthAccounts;
import cn.aiplatform.security.internal.application.AuthChecks;
import cn.aiplatform.security.internal.application.AuthPolicyService;
import cn.aiplatform.security.internal.application.CredentialsService;
import cn.aiplatform.security.internal.application.SecuritySettings;
import cn.aiplatform.security.internal.application.SessionManager;
import cn.aiplatform.security.internal.application.port.AccountStore;
import cn.aiplatform.security.internal.domain.PasswordState;
import cn.aiplatform.security.internal.domain.SubjectKind;
import cn.aiplatform.security.internal.infrastructure.web.AuthResponseWriter;
import cn.aiplatform.shared.security.ApiAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 凭据、本人账户及公开认证选项边界，不暴露编码密码。 */
@RestController
public class CredentialController {
  /** 凭据流程。 */
  private final CredentialsService credentials;

  /** 框架会话撤销协调。 */
  private final SessionManager sessions;

  /** 当前身份。 */
  private final AuthAccounts identities;

  /** 元数据只用于本人受控投影。 */
  private final AccountStore accounts;

  /** 部署设置。 */
  private final SecuritySettings settings;

  /** 当前注册策略。 */
  private final AuthPolicyService policies;

  /** 组织名称通过公开契约读取，个人页不显示难以理解的内部ID。 */
  private final OrganizationDirectory organizations;

  /** 框架提供方元数据仅用于声明企业退出是否可用。 */
  private final ObjectProvider<ClientRegistrationRepository> clients;

  public CredentialController(
      CredentialsService credentials,
      SessionManager sessions,
      AuthAccounts identities,
      AccountStore accounts,
      SecuritySettings settings,
      AuthPolicyService policies,
      OrganizationDirectory organizations,
      ObjectProvider<ClientRegistrationRepository> clients) {
    this.credentials = credentials;
    this.sessions = sessions;
    this.identities = identities;
    this.accounts = accounts;
    this.settings = settings;
    this.policies = policies;
    this.organizations = organizations;
    this.clients = clients;
  }

  /**
   * 公开非秘密选项。
   *
   * @return 可用入口与注册模式
   */
  @GetMapping("/api/v1/auth/options")
  @ApiAccess(kind = ApiAccess.Kind.PUBLIC, name = "公开非秘密选项。")
  public Map<String, Object> options() {
    return Map.of(
        "registrationMode",
        policies.current().registrationMode(),
        "localLoginAvailable",
        true,
        "bootstrapLoginAvailable",
        true,
        "passwordRecovery",
        "ADMIN_ASSISTED",
        "sso",
        Map.of(
            "enabled",
            settings.getOidc().isEnabled(),
            "displayName",
            settings.getOidc().getDisplayName(),
            "entryUrl",
            "/oauth2/authorization/enterprise"));
  }

  /**
   * 管理员查看目标用户认证摘要。
   *
   * @param id 稳定用户ID
   * @return 非秘密摘要
   */
  @GetMapping("/api/v1/users/{id}/authentication")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = SecurityPermissions.AUTH_USER_READ,
      name = "管理员查看目标用户认证摘要。")
  public Map<String, Object> summary(@PathVariable String id) {
    return credentials.summary(id);
  }

  /**
   * 发放链接只在该响应展示。
   *
   * @param id 稳定用户ID
   * @param input 版本/用途/原因
   * @param request 当前会话
   * @return 一次性设置链接
   */
  @PostMapping("/api/v1/users/{id}/password-tickets")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = SecurityPermissions.AUTH_PASSWORD_ISSUE,
      name = "发放链接只在该响应展示。")
  public ResponseEntity<Map<String, Object>> issue(
      @PathVariable String id,
      @Valid @RequestBody CredentialRequests.Issue input,
      HttpServletRequest request) {
    RecentAuthentication.require(request);
    return ResponseEntity.status(201)
        .cacheControl(CacheControl.noStore())
        .body(credentials.issue(id, input.version(), input.purpose(), input.reason()));
  }

  /**
   * 持票设置后结束当前浏览器身份，不自动登录。
   *
   * @param input 票据及新密码
   * @param request 当前请求
   */
  @PostMapping("/api/v1/auth/password-tickets/consume")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @ApiAccess(kind = ApiAccess.Kind.PUBLIC, name = "持票设置后结束当前浏览器身份，不自动登录。")
  public void consume(
      @Valid @RequestBody CredentialRequests.Consume input, HttpServletRequest request) {
    credentials.consume(input.token(), input.newPassword(), input.confirmPassword());
    var session = request.getSession(false);
    if (session != null) session.invalidate();
    SecurityContextHolder.clearContext();
  }

  /**
   * 本人只读账户，不获得后台管理数据。
   *
   * @return 当前身份与可用认证方式
   */
  @GetMapping("/api/v1/me")
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "本人只读账户，不获得后台管理数据。")
  public Map<String, Object> me() {
    var principal = AuthChecks.principal();
    var account = accounts.find(principal.authAccountId());
    var identity = identities.identity(account);
    Map<String, Object> result = new LinkedHashMap<>(AuthResponseWriter.identity(principal));
    result.put("institutionId", identity.institutionId());
    result.put("departmentId", identity.departmentId());
    result.put(
        "institutionName",
        identity.institutionId() == null
            ? null
            : organizations
                .names(false, Set.of(identity.institutionId()))
                .get(identity.institutionId()));
    result.put(
        "departmentName",
        identity.departmentId() == null
            ? null
            : organizations
                .names(true, Set.of(identity.departmentId()))
                .get(identity.departmentId()));
    result.put("passwordState", account.passwordState());
    result.put("displayName", identity.displayName());
    var repository = clients.getIfAvailable();
    result.put(
        "enterpriseLogoutAvailable",
        "OIDC".equals(principal.loginMethod())
            && repository != null
            && repository
                    .findByRegistrationId("enterprise")
                    .getProviderDetails()
                    .getConfigurationMetadata()
                    .get("end_session_endpoint")
                != null);
    result.put(
        "authentication",
        principal.subjectKind() == SubjectKind.USER
            ? credentials.summary(principal.userId())
            : Map.of("passwordState", PasswordState.READY));
    return result;
  }

  /**
   * 本人改密后退出全部平台会话。
   *
   * @param input 当前与新密码
   * @param request 当前会话
   */
  @PostMapping("/api/v1/me/password")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "本人改密后退出全部平台会话。")
  public void change(
      @Valid @RequestBody CredentialRequests.Change input, HttpServletRequest request) {
    credentials.change(input.currentPassword(), input.newPassword(), input.confirmPassword());
    request.getSession().invalidate();
    SecurityContextHolder.clearContext();
  }

  /**
   * 服务端记录重新认证时间。
   *
   * @param input 当前身份域密码
   * @param request 当前会话
   */
  @PostMapping("/api/v1/auth/reauthenticate")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "服务端记录重新认证时间。")
  public void reauthenticate(
      @Valid @RequestBody CredentialRequests.Reauthenticate input, HttpServletRequest request) {
    credentials.reauthenticate(input.currentPassword());
    request.getSession().setAttribute("reauthenticatedAt", System.currentTimeMillis());
  }

  /**
   * 只退出当前主体的所有设备。
   *
   * @param request 当前请求
   */
  @PostMapping("/api/v1/session/logout-all")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "只退出当前主体的所有设备。")
  public void logoutAll(HttpServletRequest request) {
    sessions.logoutAll();
    request.getSession().invalidate();
    SecurityContextHolder.clearContext();
  }
}
