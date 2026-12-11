package cn.aiplatform.user.internal.domain;

/** 用户业务生命周期；认证凭据状态由F03独立负责。 */
public enum UserStatus {
  ACTIVE,
  DISABLED,
  CLOSED
}
