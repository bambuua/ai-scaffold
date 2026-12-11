package cn.aiplatform.user.api;

/** 认证所需的用户权威快照，不包含密码、角色或数据库实体。 */
public interface UserIdentity {
  record Snapshot(
      String id,
      String username,
      String displayName,
      String institutionId,
      String departmentId,
      long accessVersion,
      boolean active,
      boolean organizationValid) {}

  /**
   * 按规范化账号定位身份。
   *
   * @param username 规范化账号
   * @return 身份或空
   */
  Snapshot byUsername(String username);

  /**
   * 按稳定用户ID重验身份。
   *
   * @param id 用户ID
   * @return 身份或空
   */
  Snapshot byId(String id);

  /**
   * 在组织结构锁之后锁定有界用户批次，供授权写入防止状态竞态。
   *
   * @param ids 已去重、最多100个用户ID
   * @return 存在用户的权威身份，缺失用户不伪造
   */
  java.util.List<Snapshot> lockByIds(java.util.List<String> ids);

  /**
   * 批量取得当前页资料；只补充展示，不据此修改分页总数。
   *
   * @param ids 当前页最多100个用户ID
   * @return 实际存在的资料
   */
  java.util.List<Profile> profiles(java.util.List<String> ids);

  /** 角色成员页面所需的只读资料，不暴露凭据或内部实体。 */
  record Profile(
      /** 用户ID。 */
      String id,
      /** 规范化账号。 */
      String username,
      /** 显示姓名。 */
      String displayName,
      /** 唯一所属机构。 */
      String institutionId,
      /** 可空部门。 */
      String departmentId,
      /** 当前用户生命周期状态。 */
      String status) {}
}
