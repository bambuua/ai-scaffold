package cn.aiplatform.shared.error;

/** 全平台通用响应码；组织专属错误保留在组织领域枚举。 */
public enum CommonCode implements ErrorCode {
  SUCCESS(null),
  DATA_CONFLICT(ErrorCategory.CONFLICT),
  VALIDATION_ERROR(ErrorCategory.VALIDATION),
  RESOURCE_NOT_FOUND(ErrorCategory.NOT_FOUND),
  METHOD_NOT_ALLOWED(ErrorCategory.VALIDATION),
  UNSUPPORTED_MEDIA_TYPE(ErrorCategory.VALIDATION),
  UNAUTHENTICATED(ErrorCategory.UNAUTHENTICATED),
  AUTHENTICATION_FAILED(ErrorCategory.UNAUTHENTICATED),
  FORBIDDEN(ErrorCategory.FORBIDDEN),
  ETAG_REQUIRED(ErrorCategory.PRECONDITION_REQUIRED),
  ETAG_MISMATCH(ErrorCategory.PRECONDITION_FAILED),
  FILE_TOO_LARGE(ErrorCategory.TOO_LARGE),
  DEPENDENCY_UNAVAILABLE(ErrorCategory.UNAVAILABLE),
  INTERNAL_ERROR(ErrorCategory.INTERNAL);

  /** 错误的领域无关分类；成功没有失败分类。 */
  private final ErrorCategory category;

  CommonCode(ErrorCategory category) {
    this.category = category;
  }

  @Override
  public String code() {
    return name();
  }

  @Override
  public ErrorCategory category() {
    return category;
  }
}
