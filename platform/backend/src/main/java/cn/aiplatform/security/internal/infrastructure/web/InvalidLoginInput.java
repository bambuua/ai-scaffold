package cn.aiplatform.security.internal.infrastructure.web;

import org.springframework.security.core.AuthenticationException;

/** 输入格式错误与正确格式的认证失败分开，不泄露账号是否存在。 */
public final class InvalidLoginInput extends AuthenticationException {
  public InvalidLoginInput() {
    super("登录参数格式不正确");
  }
}
