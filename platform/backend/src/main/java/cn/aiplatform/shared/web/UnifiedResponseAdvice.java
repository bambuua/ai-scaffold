package cn.aiplatform.shared.web;

import org.slf4j.MDC;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/** 只包装JSON业务数据；错误响应已成型，文件和流响应不进入本Advice。 */
@RestControllerAdvice(basePackages = "cn.aiplatform")
public class UnifiedResponseAdvice implements ResponseBodyAdvice<Object> {
  @Override
  public boolean supports(
      MethodParameter method, Class<? extends HttpMessageConverter<?>> converter) {
    return method.getParameterType() != void.class
        && method.getParameterType() != Void.class
        && JacksonJsonHttpMessageConverter.class.isAssignableFrom(converter);
  }

  @Override
  public Object beforeBodyWrite(
      Object body,
      MethodParameter method,
      MediaType contentType,
      Class<? extends HttpMessageConverter<?>> converter,
      ServerHttpRequest request,
      ServerHttpResponse response) {
    // 无内容响应不生成JSON外壳，避免破坏删除、退出等204契约。
    if (response instanceof ServletServerHttpResponse servlet
        && (servlet.getServletResponse().getStatus() == 204
            || servlet.getServletResponse().getStatus() == 205)) return null;
    return body instanceof ApiResponse<?> ? body : ApiResponse.success(body, MDC.get("traceId"));
  }
}
