package cn.aiplatform.security.internal.domain;

/** ManagedSessionState稳定状态标识，不使用数字魔数。 */
public enum ManagedSessionState {
  ACTIVE,
  REVOKED,
  ENDED
}
