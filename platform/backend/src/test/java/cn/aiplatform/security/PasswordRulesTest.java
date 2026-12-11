package cn.aiplatform.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cn.aiplatform.security.internal.domain.PasswordRules;
import cn.aiplatform.shared.error.BusinessException;
import org.junit.jupiter.api.Test;

/** 先定义密码异常输入及Unicode边界，业务规则不得静默裁剪密码。 */
class PasswordRulesTest {
  @Test
  void invalidPasswordInputsAreRejected() {
    for (String input :
        new String[] {"short", " ".repeat(15), "x".repeat(129), "password123456789"})
      assertThatThrownBy(() -> PasswordRules.validate("test.user", input, input))
          .isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> PasswordRules.validate("test.user", "安全的中文密码".repeat(3), "不同密码"))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void unicodeAndSpacesAreNotTruncatedOrTrimmed() {
    String password = " 安全的中文口令".repeat(4) + " ";
    assertThatCode(() -> PasswordRules.validate("test.user", password, password))
        .doesNotThrowAnyException();
  }
}
