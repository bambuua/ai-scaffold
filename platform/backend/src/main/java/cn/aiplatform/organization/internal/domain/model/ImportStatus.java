package cn.aiplatform.organization.internal.domain.model;

/** 预检任务状态，只有READY可以首次确认。 */
public enum ImportStatus {
  READY,
  INVALID,
  COMMITTED
}
