package cn.aiplatform.organization.api;

/** 用户模块所需组织公开契约；调用者必须在写事务中先获取结构锁。 */
public interface OrganizationDirectory {
  /** 在当前事务获取组织结构锁，固定为第一把锁。 */
  void lock();

  /**
   * 校验机构及部门完整启用路径与唯一归属。
   *
   * @param institutionId 目标机构ID
   * @param departmentId 可空部门ID
   */
  void validateAssignment(String institutionId, String departmentId);

  /**
   * 校验组织授权锚点及完整启用路径。
   *
   * @param department 是否部门
   * @param id 锚点ID
   */
  void validateScopeAnchor(boolean department, String id);

  /**
   * 按当前页ID批量查询组织名称。
   *
   * @param department 是否部门
   * @param ids 有界当前页ID集合
   * @return 组织名称，缺失ID不填造假名称
   */
  java.util.Map<String, String> names(boolean department, java.util.Set<String> ids);

  /**
   * 检查查询部门与机构归属，不要求启用状态。
   *
   * @param institutionId 所属机构
   * @param departmentId 部门ID
   * @return 是否属于同一机构
   */
  boolean containsDepartment(String institutionId, String departmentId);
}
