package cn.aiplatform.organization.internal.application.port;

/** 组织编码占用登记端口；删除后仍保留已用编码，禁止复用。 */
public interface OrganizationCodeRegistry {
  /**
   * 登记已用编码墓碑，删除业务记录后仍不得复用。
   *
   * @param kind 机构或部门类型标识，必须来自允许的类型集合。
   * @param code 已规范化组织编码；创建后不变，历史使用后不可复用。
   */
  void reserveCode(String kind, String code);
}
