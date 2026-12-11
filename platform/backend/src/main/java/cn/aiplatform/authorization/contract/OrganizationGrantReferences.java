package cn.aiplatform.authorization.contract;

/** 组织退役前检查角色授予引用，调用方持有组织结构锁。 */
public interface OrganizationGrantReferences {
  /**
   * @param department 是否部门
   * @param id 组织ID
   * @return 是否仍有角色授予
   */
  boolean referenced(boolean department, String id);
}
