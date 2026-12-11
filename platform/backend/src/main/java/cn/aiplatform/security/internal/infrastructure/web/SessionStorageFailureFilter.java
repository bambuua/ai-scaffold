package cn.aiplatform.security.internal.infrastructure.web;

import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.shared.observability.ExceptionDiagnostics;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/** 会话读取可能发生在Security链之前；存储故障统一503，绝不静默换库或按匿名继续。 */
public final class SessionStorageFailureFilter extends OncePerRequestFilter {
  /** 与全局响应相同的JSON配置。 */
  private final ObjectMapper json;

  public SessionStorageFailureFilter(ObjectMapper json) {
    this.json = json;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws IOException, ServletException {
    try {
      chain.doFilter(request, response);
    } catch (DataAccessException ex) {
      LoggerFactory.getLogger(getClass())
          .error("会话存储访问失败 diagnostic={}", ExceptionDiagnostics.stackTrace(ex));
      if (response.isCommitted()) throw ex;
      response.resetBuffer();
      AuthResponseWriter.failure(
          request, response, json, 503, AuthError.AUTH_STORAGE_UNAVAILABLE, "认证存储暂不可用，请稍后重试");
    }
  }
}
