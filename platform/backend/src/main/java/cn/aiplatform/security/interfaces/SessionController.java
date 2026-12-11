package cn.aiplatform.security.interfaces;

import cn.aiplatform.shared.security.ApiAccess;
import java.util.Map;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 公开会话状态与CSRF，不将普通用户硬编码为管理员。 */
@RestController
@RequestMapping("/api/v1/session")
public class SessionController {
  /**
   * 返回当前会话的CSRF令牌，适用于登录与后续写操作。
   *
   * @return 当前会话的CSRF令牌及请求头名称。
   * @param token 服务端生成的CSRF或预检令牌，不得记日志。
   */
  @GetMapping("/csrf")
  @ApiAccess(kind = ApiAccess.Kind.PUBLIC, name = "返回当前会话的CSRF令牌，适用于登录与后续写操作。")
  public CsrfToken csrf(CsrfToken token) {
    return token;
  }

  /**
   * 返回当前会话状态；匿名请求不包含企业业务数据。
   *
   * @return 当前认证状态和必要主体信息。
   * @param request 当前请求，用于读取会话身份确认状态。
   */
  @GetMapping
  @ApiAccess(kind = ApiAccess.Kind.PUBLIC, name = "返回当前会话状态；匿名请求不包含企业业务数据。")
  public Map<String, Object> session(jakarta.servlet.http.HttpServletRequest request) {
    var authentication =
        org.springframework.security.core.context.SecurityContextHolder.getContext()
            .getAuthentication();
    if (authentication != null
        && authentication.getPrincipal()
            instanceof cn.aiplatform.security.internal.domain.PlatformIdentity p) {
      var data =
          new java.util.LinkedHashMap<>(
              cn.aiplatform.security.internal.infrastructure.web.AuthResponseWriter.identity(
                  p.platform()));
      data.put(
          "recentPasswordConfirmation",
          cn.aiplatform.security.internal.interfaces.http.RecentAuthentication.isRecent(
              request, p.platform()));
      return data;
    }
    return Map.of("authenticated", false, "recentPasswordConfirmation", false);
  }
}
