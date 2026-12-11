package cn.aiplatform.authorization.internal.rbac.domain;

import cn.aiplatform.shared.error.ErrorCategory;
import cn.aiplatform.shared.error.ErrorCode;

/** RBAC稳定错误，传输状态由公共错误分类处理。 */
public enum RbacError implements ErrorCode {
  ROLE_NOT_FOUND(ErrorCategory.NOT_FOUND),
  ROLE_CODE_EXISTS(ErrorCategory.CONFLICT),
  ROLE_IN_USE(ErrorCategory.CONFLICT),
  ROLE_DISABLED(ErrorCategory.CONFLICT),
  ROLE_PROTECTED(ErrorCategory.CONFLICT),
  MENU_NOT_GRANTABLE(ErrorCategory.CONFLICT),
  ROLE_ASSIGNMENT_INVALID(ErrorCategory.CONFLICT),
  UNKNOWN_PERMISSION(ErrorCategory.VALIDATION),
  GRANT_DEPENDENCY_MISSING(ErrorCategory.VALIDATION),
  RESOURCE_SCOPE_NOT_READY(ErrorCategory.FORBIDDEN);
  private final ErrorCategory category;

  RbacError(ErrorCategory category) {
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
