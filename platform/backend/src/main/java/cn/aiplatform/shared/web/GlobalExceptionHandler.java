package cn.aiplatform.shared.web;

import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.error.ErrorCode;
import cn.aiplatform.shared.error.FailureAudit;
import cn.aiplatform.shared.observability.ExceptionDiagnostics;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** 全局 HTTP 错误映射；业务状态、输入错误与内部故障不混为同一种冲突。 */
@RestControllerAdvice
public class GlobalExceptionHandler {
  private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  /** 独立事务失败审计端口，避免随业务回滚丢失证据。 */
  private final FailureAudit audit;

  public GlobalExceptionHandler(FailureAudit audit) {
    this.audit = audit;
  }

  @ExceptionHandler(BusinessException.class)
  ResponseEntity<ApiResponse<Void>> business(BusinessException e, HttpServletRequest request) {
    int status =
        switch (e.errorCode().category()) {
          case VALIDATION -> e.errorCode() == CommonCode.UNSUPPORTED_MEDIA_TYPE ? 415 : 400;
          case UNAUTHENTICATED -> 401;
          case FORBIDDEN -> 403;
          case NOT_FOUND -> 404;
          case CONFLICT -> 409;
          case UNAVAILABLE -> 503;
          case PRECONDITION_REQUIRED -> 428;
          case PRECONDITION_FAILED -> 412;
          case TOO_LARGE -> 413;
          case INTERNAL -> 500;
        };
    return error(status, e.errorCode(), e.getMessage(), e.details(), request);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ApiResponse<Void>> validation(
      MethodArgumentNotValidException e, HttpServletRequest request) {
    var fields = new TreeMap<String, String>();
    e.getBindingResult()
        .getFieldErrors()
        .forEach(
            f ->
                fields.put(
                    f.getField(), Objects.requireNonNullElse(f.getDefaultMessage(), "输入无效")));
    return error(400, CommonCode.VALIDATION_ERROR, "请检查表单字段", Map.of("fields", fields), request);
  }

  @ExceptionHandler({
    IllegalArgumentException.class,
    HttpMessageNotReadableException.class,
    MethodArgumentTypeMismatchException.class,
    MissingServletRequestParameterException.class
  })
  ResponseEntity<ApiResponse<Void>> invalid(Exception e, HttpServletRequest request) {
    return error(400, CommonCode.VALIDATION_ERROR, "请求格式或字段无效", Map.of(), request);
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<ApiResponse<Void>> conflict(Exception e, HttpServletRequest request) {
    return error(409, CommonCode.DATA_CONFLICT, "编码、同级名称或引用关系冲突", Map.of(), request);
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  ResponseEntity<ApiResponse<Void>> oversized(Exception e, HttpServletRequest request) {
    return error(413, CommonCode.FILE_TOO_LARGE, "文件不能超过10MB", Map.of(), request);
  }

  @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
  ResponseEntity<ApiResponse<Void>> notFound(Exception e, HttpServletRequest request) {
    return error(404, CommonCode.RESOURCE_NOT_FOUND, "请求资源不存在", Map.of(), request);
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  ResponseEntity<ApiResponse<Void>> methodNotAllowed(Exception e, HttpServletRequest request) {
    return error(405, CommonCode.METHOD_NOT_ALLOWED, "请求方法不受支持", Map.of(), request);
  }

  @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
  ResponseEntity<ApiResponse<Void>> unsupportedMediaType(Exception e, HttpServletRequest request) {
    return error(415, CommonCode.UNSUPPORTED_MEDIA_TYPE, "请求内容类型不受支持", Map.of(), request);
  }

  @ExceptionHandler({
    org.springframework.dao.DataAccessResourceFailureException.class,
    org.springframework.dao.QueryTimeoutException.class,
    org.springframework.transaction.CannotCreateTransactionException.class
  })
  ResponseEntity<ApiResponse<Void>> dependencyUnavailable(Exception e, HttpServletRequest request) {
    LOG.error(
        "依赖存储不可用 traceId={} diagnostic={}", MDC.get("traceId"), ExceptionDiagnostics.stackTrace(e));
    return error(503, CommonCode.DEPENDENCY_UNAVAILABLE, "依赖存储暂不可用，请稍后重试", Map.of(), request);
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ApiResponse<Void>> internal(Exception e, HttpServletRequest request) {
    // 不记录可能含 SQL、凭据或上传原文的异常消息；通过追踪标识关联受控诊断。
    LOG.error(
        "请求内部失败 code={} traceId={} stack={}",
        CommonCode.INTERNAL_ERROR.code(),
        MDC.get("traceId"),
        ExceptionDiagnostics.stackTrace(e));
    return error(500, CommonCode.INTERNAL_ERROR, "处理失败，请使用追踪标识联系管理员", Map.of(), request);
  }

  private ResponseEntity<ApiResponse<Void>> error(
      int status,
      ErrorCode code,
      String message,
      Map<String, Object> details,
      HttpServletRequest request) {
    try {
      audit.rejected("HTTP_" + request.getMethod(), code.code());
    } catch (RuntimeException failure) {
      LOG.error(
          "失败审计写入异常 traceId={} stack={}",
          MDC.get("traceId"),
          ExceptionDiagnostics.stackTrace(failure));
    }
    LoggerFactory.getLogger(getClass())
        .warn("请求失败 code={} status={} traceId={}", code.code(), status, MDC.get("traceId"));
    return ResponseEntity.status(status)
        .body(
            ApiResponse.failure(
                code,
                message,
                (String) request.getAttribute(RequestTraceFilter.ATTRIBUTE),
                details));
  }
}
