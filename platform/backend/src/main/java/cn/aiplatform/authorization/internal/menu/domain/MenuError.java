package cn.aiplatform.authorization.internal.menu.domain;

import cn.aiplatform.shared.error.ErrorCategory;
import cn.aiplatform.shared.error.ErrorCode;

/** 菜单稳定业务错误；不通过中文文案判断错误类别。 */
public enum MenuError implements ErrorCode {
  MENU_NOT_FOUND(ErrorCategory.NOT_FOUND),
  CATALOG_CHANGED(ErrorCategory.CONFLICT),
  PAGE_NOT_AVAILABLE(ErrorCategory.CONFLICT),
  MENU_CODE_EXISTS(ErrorCategory.CONFLICT),
  PAGE_ALREADY_BOUND(ErrorCategory.CONFLICT),
  MENU_PARENT_INVALID(ErrorCategory.CONFLICT),
  MENU_CYCLE(ErrorCategory.CONFLICT),
  MENU_DEPTH_EXCEEDED(ErrorCategory.CONFLICT),
  MENU_HAS_CHILDREN(ErrorCategory.CONFLICT),
  MENU_REFERENCED(ErrorCategory.CONFLICT),
  MENU_PROTECTED(ErrorCategory.CONFLICT),
  MENU_CAPACITY_EXCEEDED(ErrorCategory.CONFLICT),
  MENU_NOT_DISABLED(ErrorCategory.CONFLICT);
  private final ErrorCategory category;

  MenuError(ErrorCategory category) {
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
