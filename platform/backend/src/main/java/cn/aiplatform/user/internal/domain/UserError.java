package cn.aiplatform.user.internal.domain;

import cn.aiplatform.shared.error.ErrorCategory;
import cn.aiplatform.shared.error.ErrorCode;

/** 用户业务响应码，禁止在各层散落字符串。 */
public enum UserError implements ErrorCode {
  USER_NOT_FOUND(ErrorCategory.NOT_FOUND),
  USER_USERNAME_CONFLICT(ErrorCategory.CONFLICT),
  USER_VERSION_CONFLICT(ErrorCategory.CONFLICT),
  USER_STATE_CONFLICT(ErrorCategory.CONFLICT),
  USER_ORGANIZATION_INVALID(ErrorCategory.CONFLICT),
  USER_CONFIRMATION_MISMATCH(ErrorCategory.VALIDATION);
  private final ErrorCategory category;

  UserError(ErrorCategory category) {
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
