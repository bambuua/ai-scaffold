package cn.aiplatform.organization.internal.domain.model;

import cn.aiplatform.shared.error.ErrorCategory;
import cn.aiplatform.shared.error.ErrorCode;

/** 组织模块稳定错误码，新增模块不向公共枚举堆积领域语义。 */
public enum OrganizationError implements ErrorCode {
  ORG_NOT_FOUND(ErrorCategory.NOT_FOUND),
  ORG_CAPABILITY_UNAVAILABLE(ErrorCategory.UNAVAILABLE),
  ORG_DUPLICATE_CODE(ErrorCategory.CONFLICT),
  ORG_UNIQUE_OR_REFERENCE_CONFLICT(ErrorCategory.CONFLICT),
  ORG_CYCLE(ErrorCategory.CONFLICT),
  ORG_PARENT_NOT_FOUND(ErrorCategory.CONFLICT),
  ORG_PARENT_DISABLED(ErrorCategory.CONFLICT),
  ORG_CROSS_INSTITUTION(ErrorCategory.CONFLICT),
  ORG_VERSION_CONFLICT(ErrorCategory.CONFLICT),
  ORG_INVALID_STATE(ErrorCategory.CONFLICT),
  ORG_DEPENDENCY_UNKNOWN(ErrorCategory.CONFLICT),
  ORG_DEPENDENCY_EXISTS(ErrorCategory.CONFLICT),
  ORG_CAPACITY_LIMIT(ErrorCategory.CONFLICT),
  IMPORT_INVALID(ErrorCategory.VALIDATION),
  IMPORT_EXPIRED(ErrorCategory.CONFLICT),
  IMPORT_STALE(ErrorCategory.CONFLICT);

  /** Web层按分类映射状态，不依赖异常文本推断。 */
  private final ErrorCategory category;

  OrganizationError(ErrorCategory category) {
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
