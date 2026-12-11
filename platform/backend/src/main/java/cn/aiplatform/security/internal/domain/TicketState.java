package cn.aiplatform.security.internal.domain;

/** TicketState稳定状态标识，不使用数字魔数。 */
public enum TicketState {
  UNUSED,
  USED,
  REVOKED
}
