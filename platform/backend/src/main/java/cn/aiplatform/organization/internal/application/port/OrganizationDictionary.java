package cn.aiplatform.organization.internal.application.port;

/** 启用组织类型字典校验端口，机构与部门类型分别管理。 */
public interface OrganizationDictionary {
  /**
   * 验证启用字典类型；部门允许空值，机构必填。
   *
   * @param kind 机构或部门类型标识，必须来自允许的类型集合。
   * @param code 已规范化组织编码；创建后不变，历史使用后不可复用。
   */
  void validateType(String kind, String code);
}
