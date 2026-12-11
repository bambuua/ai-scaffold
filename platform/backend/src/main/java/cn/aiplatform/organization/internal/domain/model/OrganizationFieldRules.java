package cn.aiplatform.organization.internal.domain.model;

import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import java.util.Locale;
import java.util.Map;

/** 只共享无状态字段校验，不合并机构和部门的业务字段或实体。 */
final class OrganizationFieldRules {
  private OrganizationFieldRules() {}

  static String code(String value) {
    String code = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
    if (!code.matches("[A-Z0-9_-]{1,64}")) fail("code", "编码须为1–64位字母、数字、下划线或连字符");
    return code;
  }

  static String name(String value) {
    String name = value == null ? "" : value.strip();
    if (name.isEmpty() || name.length() > 100) fail("name", "名称须为1–100字符");
    return name;
  }

  static String optional(String value, int max, String field) {
    if (value == null || value.isBlank()) return null;
    String text = value.strip();
    if (text.length() > max) fail(field, "字段超过长度限制");
    return text;
  }

  static void sort(int value) {
    if (value < 0 || value > 999999) fail("sortOrder", "排序范围为0–999999");
  }

  static void fail(String field, String message) {
    throw new BusinessException(CommonCode.VALIDATION_ERROR, message, Map.of("field", field));
  }
}
