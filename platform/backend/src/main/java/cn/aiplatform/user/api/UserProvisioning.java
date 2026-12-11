package cn.aiplatform.user.api;

/** 审核注册复用用户权威创建入口；调用者必须在事务内先获得组织锁。 */
public interface UserProvisioning {
  /**
   * 创建具备合法唯一组织的用户。
   *
   * @param username 期望账号
   * @param name 显示姓名
   * @param institutionId 机构
   * @param departmentId 可空部门
   * @param email 联系邮箱，不代表已验证
   * @return 稳定用户ID
   */
  String create(
      String username, String name, String institutionId, String departmentId, String email);
}
