package cn.aiplatform.security.internal.infrastructure.web;

import cn.aiplatform.shared.web.BoundedJsonBodyFilter;
import jakarta.servlet.http.HttpServletRequest;
import tools.jackson.databind.ObjectMapper;

/** 认证入口保留既有16KB上限，底层有界读取复用公共设施。 */
public final class AuthBodyLimitFilter extends BoundedJsonBodyFilter {
  /** 认证不传文件/大集合，不能因RBAC批次需求放大认证请求上限。 */
  private static final int AUTH_JSON_BYTES = 16 * 1024;

  public AuthBodyLimitFilter(ObjectMapper json) {
    super(json, AuthBodyLimitFilter::authenticationPath, AUTH_JSON_BYTES);
  }

  private static boolean authenticationPath(HttpServletRequest request) {
    String path = request.getRequestURI();
    return path.startsWith("/api/v1/auth/")
        || path.startsWith("/api/v1/registration-applications")
        || path.equals("/api/v1/me/password")
        || path.matches("/api/v1/users/[^/]+/(password-tickets|oidc-binding(/revoke)?)");
  }
}
