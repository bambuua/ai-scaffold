package cn.aiplatform.authorization.internal.menu.domain;

/** 节点保存状态；后代有效状态另需检查祖先，不能据此授予接口权限。 */
public enum MenuStatus {
  ENABLED,
  DISABLED
}
