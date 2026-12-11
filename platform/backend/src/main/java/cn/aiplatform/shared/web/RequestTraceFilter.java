package cn.aiplatform.shared.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** 在安全过滤器之前生成可信请求标识，并在请求结束时恢复线程追踪上下文。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestTraceFilter extends OncePerRequestFilter {
  private static final Logger LOG = LoggerFactory.getLogger(RequestTraceFilter.class);
  public static final String ATTRIBUTE = RequestTraceFilter.class.getName() + ".traceId";

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String traceId = UUID.randomUUID().toString();
    request.setAttribute(ATTRIBUTE, traceId);
    response.setHeader("X-Trace-Id", traceId);
    String previous = MDC.get("traceId");
    MDC.put("traceId", traceId);
    long started = System.nanoTime();
    try {
      chain.doFilter(request, response);
    } finally {
      String path = request.getRequestURI().replaceAll("[\\r\\n]", "_");
      if (path.length() > 250) path = path.substring(0, 250);
      LOG.info(
          "请求完成 method={} path={} status={} durationMs={} traceId={}",
          request.getMethod(),
          path,
          response.getStatus(),
          (System.nanoTime() - started) / 1_000_000,
          traceId);
      if (previous == null) MDC.remove("traceId");
      else MDC.put("traceId", previous);
    }
  }
}
