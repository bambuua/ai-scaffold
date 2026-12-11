package cn.aiplatform.security.internal.domain;

/** PasswordState稳定状态标识，不使用数字魔数。 */
public enum PasswordState {
  UNSET,
  READY,
  RESET_REQUIRED
}
