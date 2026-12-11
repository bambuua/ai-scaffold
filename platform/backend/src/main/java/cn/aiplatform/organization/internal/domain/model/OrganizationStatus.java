package cn.aiplatform.organization.internal.domain.model;

/** 组织状态，不把删除混为生命周期状态。 */
public enum OrganizationStatus {
  ACTIVE,
  DISABLED
}
