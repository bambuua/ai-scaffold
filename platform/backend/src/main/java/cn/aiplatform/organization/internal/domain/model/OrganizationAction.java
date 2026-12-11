package cn.aiplatform.organization.internal.domain.model;

/** 已完成组织变更事件的动作。 */
public enum OrganizationAction {
  CREATED,
  UPDATED,
  MOVED,
  ENABLED,
  DISABLED,
  DELETED
}
