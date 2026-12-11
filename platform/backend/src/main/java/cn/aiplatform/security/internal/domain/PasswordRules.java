package cn.aiplatform.security.internal.domain;

import cn.aiplatform.shared.error.BusinessException;
import java.util.Locale;
import java.util.Set;

/** 明确且有限的密码规则，不裁剪/规范化原密码，不自实现密码散列。 */
public final class PasswordRules {
  private static final Set<String> COMMON =
      Set.of(
          "password123456789",
          "123456789012345",
          "qwertyuiop123456",
          "admin1234567890",
          "letmein123456789");

  private PasswordRules() {}

  /**
   * 校验新密码及确认值。
   *
   * @param username 当前账号
   * @param password 原样新密码
   * @param confirmation 原样确认值
   */
  public static void validate(String username, String password, String confirmation) {
    if (password == null
        || !password.equals(confirmation)
        || password.isBlank()
        || password.codePointCount(0, password.length()) < 15
        || password.codePointCount(0, password.length()) > 128
        || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 512
        || password.equalsIgnoreCase(username)
        || COMMON.contains(password.toLowerCase(Locale.ROOT)))
      throw new BusinessException(
          AuthError.AUTH_PASSWORD_POLICY_VIOLATION, "密码须为15至128个字符，不可全空白或使用常见弱口令，且两次输入须一致");
  }
}
