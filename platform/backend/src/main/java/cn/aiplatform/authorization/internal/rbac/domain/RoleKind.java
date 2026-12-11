package cn.aiplatform.authorization.internal.rbac.domain;

/** 内置角色受保护；自定义角色按明确集合授权。 */
public enum RoleKind {
  BUILTIN,
  CUSTOM
}
