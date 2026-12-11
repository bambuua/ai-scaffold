package cn.aiplatform.security.config;

import cn.aiplatform.security.internal.application.SecuritySettings;
import cn.aiplatform.security.internal.application.SessionManager;
import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.security.internal.domain.PlatformIdentity;
import cn.aiplatform.security.internal.domain.PlatformPrincipal;
import cn.aiplatform.security.internal.infrastructure.web.AuthBodyLimitFilter;
import cn.aiplatform.security.internal.infrastructure.web.AuthResponseWriter;
import cn.aiplatform.security.internal.infrastructure.web.InvalidLoginInput;
import cn.aiplatform.security.internal.infrastructure.web.PlatformAuthenticationProvider;
import cn.aiplatform.security.internal.infrastructure.web.PlatformOidcUserService;
import cn.aiplatform.security.internal.infrastructure.web.RealmLoginFilter;
import cn.aiplatform.security.internal.infrastructure.web.SessionGuardFilter;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.error.FailureAudit;
import cn.aiplatform.shared.web.ApiResponse;
import cn.aiplatform.shared.web.RequestTraceFilter;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CsrfFilter;
import tools.jackson.databind.ObjectMapper;

/** 框架安全装配：分离普通/引导认证，默认拒绝未明确开放的管理访问。 */
@Configuration
@EnableMethodSecurity
public class SecurityConfiguration {
  @Bean
  PasswordEncoder passwordEncoder() {
    var pbkdf2 =
        new Pbkdf2PasswordEncoder(
            "", 16, 600000, Pbkdf2PasswordEncoder.SecretKeyFactoryAlgorithm.PBKDF2WithHmacSHA256);
    return new DelegatingPasswordEncoder(
        "pbkdf2-f03-v1", Map.of("pbkdf2-f03-v1", pbkdf2, "bcrypt", new BCryptPasswordEncoder()));
  }

  @Bean
  AuthenticationManager authenticationManager(PlatformAuthenticationProvider provider) {
    return new ProviderManager(provider);
  }

  /**
   * 配置同源会话、CSRF及受控登录Provider。
   *
   * @param http 框架安全构建器
   * @param json 平台JSON
   * @param audit 公共拒绝审计
   * @param manager 框架认证管理器
   * @param sessions 会话目录与撤销服务
   * @param settings 类型化配置
   * @return 安全过滤链
   * @throws Exception 框架配置异常
   */
  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      ObjectMapper json,
      FailureAudit audit,
      AuthenticationManager manager,
      SessionManager sessions,
      SecuritySettings settings,
      cn.aiplatform.security.internal.infrastructure.web.PublishedRequestAuthorizationManager
          authorization,
      ObjectProvider<ClientRegistrationRepository> oidcClients,
      ObjectProvider<PlatformOidcUserService> oidcUsers,
      ObjectProvider<
              org.springframework.security.oauth2.client.endpoint
                  .RestClientAuthorizationCodeTokenResponseClient>
          oidcTokens)
      throws Exception {
    var context = new HttpSessionSecurityContextRepository();
    var login = new RealmLoginFilter();
    login.setAuthenticationManager(manager);
    login.setFilterProcessesUrl("/api/v1/session/login");
    login.setSessionAuthenticationStrategy(new ChangeSessionIdAuthenticationStrategy());
    login.setSecurityContextRepository(context);
    login.setAuthenticationSuccessHandler(
        (req, res, authentication) -> {
          try {
            var principal = (PlatformPrincipal) authentication.getPrincipal();
            var session = req.getSession();
            sessions.register(
                principal,
                session.getId(),
                (String) req.getAttribute("previousSessionId"),
                req.getRemoteAddr(),
                req.getHeader("User-Agent"));
            session.setAttribute("reauthenticatedAt", principal.authenticatedAt());
            res.setContentType("application/json;charset=UTF-8");
            json.writeValue(
                res.getOutputStream(),
                ApiResponse.success(
                    AuthResponseWriter.identity(principal),
                    (String) req.getAttribute(RequestTraceFilter.ATTRIBUTE)));
          } catch (RuntimeException e) {
            var session = req.getSession(false);
            if (session != null) session.invalidate();
            SecurityContextHolder.clearContext();
            AuthResponseWriter.failure(
                req, res, json, 503, AuthError.AUTH_STORAGE_UNAVAILABLE, "会话建立失败，请重试");
          }
        });
    login.setAuthenticationFailureHandler(
        (req, res, e) -> {
          try {
            audit.rejected("SECURITY", CommonCode.AUTHENTICATION_FAILED.code());
          } catch (RuntimeException ignored) {
            org.slf4j.LoggerFactory.getLogger(getClass()).error("登录失败审计不可用");
          }
          boolean unavailable = e instanceof AuthenticationServiceException;
          boolean invalid = e instanceof InvalidLoginInput;
          AuthResponseWriter.failure(
              req,
              res,
              json,
              unavailable ? 503 : invalid ? 400 : 401,
              unavailable
                  ? AuthError.AUTH_STORAGE_UNAVAILABLE
                  : invalid ? CommonCode.VALIDATION_ERROR : CommonCode.AUTHENTICATION_FAILED,
              unavailable ? "认证服务暂不可用" : invalid ? "登录参数格式不正确" : "账号或密码不正确，或账号暂不可用");
        });
    http.securityContext(c -> c.securityContextRepository(context))
        .authorizeHttpRequests(
            a ->
                a.requestMatchers(
                        "/",
                        "/index.html",
                        "/assets/**",
                        "/error",
                        "/api/v1/session/login",
                        "/actuator/health/liveness",
                        "/actuator/health/readiness")
                    .permitAll()
                    .requestMatchers(org.springframework.http.HttpMethod.GET, "/favicon.ico")
                    .permitAll()
                    .requestMatchers(org.springframework.http.HttpMethod.HEAD, "/favicon.ico")
                    .permitAll()
                    .requestMatchers("/oauth2/**", "/login/oauth2/**")
                    .permitAll()
                    .requestMatchers("/api/v1/**")
                    .access(authorization)
                    .anyRequest()
                    .denyAll())
        .addFilterBefore(new AuthBodyLimitFilter(json), CsrfFilter.class)
        .addFilterBefore(
            new cn.aiplatform.shared.web.BoundedJsonBodyFilter(
                json,
                request ->
                    request
                        .getRequestURI()
                        .substring(request.getContextPath().length())
                        .matches("/api/v1/(roles(?:/.*)?|menu-nodes(?:/.*)?|users/[^/]+/roles)"),
                128 * 1024),
            CsrfFilter.class)
        .addFilterAfter(new SessionGuardFilter(sessions, json), SecurityContextHolderFilter.class)
        .addFilterAt(login, UsernamePasswordAuthenticationFilter.class)
        .logout(
            l ->
                l.logoutUrl("/api/v1/session/logout")
                    .addLogoutHandler(
                        (req, res, authentication) -> {
                          var session = req.getSession(false);
                          if (session != null) sessions.logout(session.getId());
                        })
                    .logoutSuccessHandler((req, res, authentication) -> res.setStatus(204)))
        .exceptionHandling(
            e ->
                e.authenticationEntryPoint(
                        (req, res, ex) ->
                            AuthResponseWriter.failure(
                                req, res, json, 401, CommonCode.UNAUTHENTICATED, "请先登录"))
                    .accessDeniedHandler(
                        (req, res, ex) -> {
                          var denied =
                              req.getAttribute("authorizationDenial")
                                      instanceof cn.aiplatform.shared.error.ErrorCode code
                                  ? code
                                  : CommonCode.FORBIDDEN;
                          audit.rejected("SECURITY", denied.code());
                          String message =
                              switch (denied.code()) {
                                case "AUTH_REAUTHENTICATION_REQUIRED" -> "请重新输入当前账号密码确认身份";
                                case "RESOURCE_SCOPE_NOT_READY" -> "当前角色未配置此接口所需的数据范围，或该操作尚未开放范围授权";
                                default -> "当前账号无权访问此接口";
                              };
                          AuthResponseWriter.failure(req, res, json, 403, denied, message);
                        }));
    if (settings.getOidc().isEnabled()) {
      var resolver =
          new org.springframework.security.oauth2.client.web
              .DefaultOAuth2AuthorizationRequestResolver(
              oidcClients.getObject(), "/oauth2/authorization");
      resolver.setAuthorizationRequestCustomizer(OAuth2AuthorizationRequestCustomizers.withPkce());
      http.oauth2Login(
          o ->
              o.authorizationEndpoint(a -> a.authorizationRequestResolver(resolver))
                  .tokenEndpoint(t -> t.accessTokenResponseClient(oidcTokens.getObject()))
                  .userInfoEndpoint(u -> u.oidcUserService(oidcUsers.getObject()))
                  .successHandler(
                      (req, res, authentication) -> {
                        try {
                          var identity = (PlatformIdentity) authentication.getPrincipal();
                          var principal = identity.platform();
                          sessions.register(
                              principal,
                              req.getSession().getId(),
                              null,
                              req.getRemoteAddr(),
                              req.getHeader("User-Agent"));
                          res.sendRedirect(settings.getPublicBaseUrl() + "/#account");
                        } catch (RuntimeException ex) {
                          var session = req.getSession(false);
                          if (session != null) session.invalidate();
                          SecurityContextHolder.clearContext();
                          res.sendRedirect(
                              settings.getPublicBaseUrl() + "/#login?error=session_failed");
                        }
                      })
                  .failureHandler(
                      (req, res, e) -> {
                        audit.rejected("SECURITY", "OIDC_LOGIN_REJECTED");
                        res.sendRedirect(
                            settings.getPublicBaseUrl() + "/#login?error=enterprise_login_failed");
                      }));
    }
    return http.build();
  }
}
