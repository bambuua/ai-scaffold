package cn.aiplatform.shared.error;

/** 错误分类与传输协议解耦，由Web层映射对应HTTP状态。 */
public enum ErrorCategory {
  VALIDATION,
  UNAUTHENTICATED,
  FORBIDDEN,
  NOT_FOUND,
  CONFLICT,
  UNAVAILABLE,
  PRECONDITION_REQUIRED,
  PRECONDITION_FAILED,
  TOO_LARGE,
  INTERNAL
}
