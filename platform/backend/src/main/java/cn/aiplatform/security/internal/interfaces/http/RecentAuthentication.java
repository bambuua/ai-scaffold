package cn.aiplatform.security.internal.interfaces.http;

import cn.aiplatform.security.internal.application.AuthChecks;
import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.shared.error.BusinessException;
import jakarta.servlet.http.HttpServletRequest;

/** 敏感操作新鲜度只认服务端会话，不接受前端recent=true。 */
public final class RecentAuthentication {
  private RecentAuthentication() {}

  /**
   * 核验最近5分钟本域密码确认。
   *
   * @param request 当前请求
   */
  public static void require(HttpServletRequest request) {
    if (!isRecent(request, AuthChecks.principal()))
      throw new BusinessException(AuthError.AUTH_REAUTHENTICATION_REQUIRED, "请重新输入当前账号密码确认身份");
  }

  /**
   * 读取服务端会话的新鲜度，状态查询与敏感写使用同一规则。
   *
   * @param request 当前请求
   * @param principal 已认证主体
   * @return 当前会话是否在密码确认有效期
   */
  public static boolean isRecent(
      HttpServletRequest request,
      cn.aiplatform.security.internal.domain.PlatformPrincipal principal) {
    var session = request.getSession(false);
    Object value = session == null ? null : session.getAttribute("reauthenticatedAt");
    long timestamp = value instanceof Number n ? n.longValue() : principal.authenticatedAt();
    return "LOCAL_PASSWORD".equals(principal.loginMethod())
        && System.currentTimeMillis() - timestamp <= 300000;
  }
}
