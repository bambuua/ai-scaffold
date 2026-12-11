package cn.aiplatform.security.internal.domain;

import cn.aiplatform.shared.error.ErrorCategory;
import cn.aiplatform.shared.error.ErrorCode;

/** 认证领域稳定响应码，不向调用方泄露内部拒绝原因。 */
public enum AuthError implements ErrorCode {
  AUTH_SESSION_EXPIRED(ErrorCategory.UNAUTHENTICATED),
  AUTH_REAUTHENTICATION_REQUIRED(ErrorCategory.FORBIDDEN),
  REGISTRATION_CLOSED(ErrorCategory.FORBIDDEN),
  AUTH_PASSWORD_POLICY_VIOLATION(ErrorCategory.VALIDATION),
  AUTH_TICKET_INVALID(ErrorCategory.VALIDATION),
  AUTH_VERSION_CONFLICT(ErrorCategory.CONFLICT),
  REGISTRATION_ALREADY_PROCESSED(ErrorCategory.CONFLICT),
  AUTH_IDENTITY_BINDING_CONFLICT(ErrorCategory.CONFLICT),
  AUTH_LOGIN_METHOD_UNAVAILABLE(ErrorCategory.CONFLICT),
  AUTH_PROVIDER_UNAVAILABLE(ErrorCategory.UNAVAILABLE),
  AUTH_STORAGE_UNAVAILABLE(ErrorCategory.UNAVAILABLE);
  private final ErrorCategory category;

  AuthError(ErrorCategory category) {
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
