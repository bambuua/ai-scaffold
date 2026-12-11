package cn.aiplatform.authorization.internal.organization.application;

import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant;
import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant.Coverage;
import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant.OrgType;
import cn.aiplatform.shared.web.PageResult;

/** 组织授予持久化边界。 */
public interface OrganizationGrantStore {
  /**
   * 分页定位某组织当前授权。
   *
   * @param type 组织类型
   * @param orgId 锚点ID
   * @param pageNum 页码
   * @param pageSize 页大小
   * @return 授予数据页
   */
  PageResult<OrganizationGrant> page(OrgType type, String orgId, int pageNum, int pageSize);

  /**
   * @param type 组织类型
   * @param orgId 锚点ID
   * @param coverage 覆盖模式
   * @param pageNum 页码
   * @param pageSize 页大小
   * @return 当前覆盖启用成员的示例和总数
   */
  PageResult<Member> preview(
      OrgType type, String orgId, Coverage coverage, int pageNum, int pageSize);

  /** 安全预览所需最少用户信息。 */
  record Member(String id, String name) {}

  /**
   * @param id 授予ID
   * @return 授予或空
   */
  OrganizationGrant find(String id);

  /**
   * @param grant 新记录
   */
  void insert(OrganizationGrant grant);

  /**
   * @param grant 新状态
   * @param expected 原版本
   * @return 受影响行数
   */
  int update(OrganizationGrant grant, long expected);

  /**
   * @param id 授予ID
   * @param expected 原版本
   * @return 受影响行数
   */
  int delete(String id, long expected);

  /**
   * @param id 角色ID
   * @return 对应角色是否有组织授予
   */
  boolean roleReferenced(String id);
}
