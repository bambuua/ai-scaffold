package cn.aiplatform.security.internal.domain;

/** RegistrationState稳定状态标识，不使用数字魔数。 */
public enum RegistrationState {
  PENDING,
  APPROVED,
  REJECTED
}
