package cn.aiplatform.security.internal.infrastructure.web;

import cn.aiplatform.security.internal.domain.PlatformPrincipal;
import cn.aiplatform.security.internal.domain.SubjectKind;
import cn.aiplatform.shared.error.ErrorCode;
import cn.aiplatform.shared.web.ApiResponse;
import cn.aiplatform.shared.web.RequestTraceFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.ObjectMapper;

/** 安全过滤链使用现有响应结构，不泄露密码、Session ID或Provider异常。 */
public final class AuthResponseWriter {
  private AuthResponseWriter() {}

  /**
   * 写安全失败。
   *
   * @param request 当前请求
   * @param response 当前响应
   * @param json 平台序列化器
   * @param status HTTP状态
   * @param code 稳定错误码
   * @param message 安全文案
   * @throws IOException 客户端输出异常
   */
  public static void failure(
      HttpServletRequest request,
      HttpServletResponse response,
      ObjectMapper json,
      int status,
      ErrorCode code,
      String message)
      throws IOException {
    response.setStatus(status);
    response.setContentType("application/json;charset=UTF-8");
    json.writeValue(
        response.getOutputStream(),
        ApiResponse.failure(
            code, message, (String) request.getAttribute(RequestTraceFilter.ATTRIBUTE), Map.of()));
  }

  /**
   * 最小身份响应。
   *
   * @param principal 已核验主体
   * @return 不包含凭据的摘要
   */
  public static Map<String, Object> identity(PlatformPrincipal principal) {
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("authenticated", true);
    result.put("subjectKind", principal.subjectKind());
    result.put("userId", principal.userId());
    result.put("username", principal.username());
    result.put("displayName", principal.displayName());
    result.put("loginMethod", principal.loginMethod());
    result.put(
        "authorities",
        List.of(principal.subjectKind() == SubjectKind.BOOTSTRAP ? "ORG_ADMIN" : "BASIC_USER"));
    result.put(
        "role", principal.subjectKind() == SubjectKind.BOOTSTRAP ? "ORG_ADMIN" : "BASIC_USER");
    return result;
  }
}
