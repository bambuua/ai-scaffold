package cn.aiplatform.security.internal.infrastructure.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/** 明确登录身份域，不让普通账号在失败后回退尝试引导域。 */
public class RealmLoginFilter extends UsernamePasswordAuthenticationFilter {
  @Override
  protected String obtainUsername(HttpServletRequest request) {
    String realm = request.getParameter("realm");
    if (realm == null) realm = "BOOTSTRAP";
    if (!"USER".equals(realm) && !"BOOTSTRAP".equals(realm)) return "INVALID:";
    String username = request.getParameter("username");
    var previous = request.getSession(false);
    if (previous != null) request.setAttribute("previousSessionId", previous.getId());
    return realm + ":" + (username == null ? "" : username);
  }
}
