package cn.aiplatform.security.internal.infrastructure.web;

import cn.aiplatform.security.internal.application.SessionManager;
import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.security.internal.domain.PlatformIdentity;
import cn.aiplatform.shared.observability.ExceptionDiagnostics;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/** 在业务授权前核验会话目录与撤权版本，公开状态查询失效时降匿名。 */
public class SessionGuardFilter extends OncePerRequestFilter {
  /** 会话权威核验。 */
  private final SessionManager sessions;

  /** 平台JSON配置。 */
  private final ObjectMapper json;

  public SessionGuardFilter(SessionManager sessions, ObjectMapper json) {
    this.sessions = sessions;
    this.json = json;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication != null
        && authentication.getPrincipal() instanceof PlatformIdentity identity) {
      try {
        var current = request.getSession(false);
        if (current == null || !sessions.valid(identity.platform(), current.getId())) {
          SecurityContextHolder.clearContext();
          if (current != null) current.invalidate();
          if (!"/api/v1/session".equals(request.getRequestURI())
              && !"/api/v1/auth/options".equals(request.getRequestURI())) {
            AuthResponseWriter.failure(
                request, response, json, 401, AuthError.AUTH_SESSION_EXPIRED, "登录已失效，请重新登录");
            return;
          }
        }
      } catch (RuntimeException e) {
        org.slf4j.LoggerFactory.getLogger(getClass())
            .error("会话权威核验失败，拒绝受保护请求 diagnostic={}", ExceptionDiagnostics.stackTrace(e));
        AuthResponseWriter.failure(
            request, response, json, 503, AuthError.AUTH_STORAGE_UNAVAILABLE, "认证服务暂不可用");
        return;
      }
    }
    chain.doFilter(request, response);
  }
}
