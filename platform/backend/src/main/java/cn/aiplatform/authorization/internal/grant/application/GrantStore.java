package cn.aiplatform.authorization.internal.grant.application;

import cn.aiplatform.shared.web.PageResult;
import java.util.Set;

/** 对象与角色两侧共享同一授权记录。 */
public interface GrantStore {
  enum SubjectType {
    ROLE,
    USER,
    INSTITUTION,
    DEPARTMENT
  }

  /** 双向定位一组授权，动作独立存储。 */
  record Target(
      /** 已登记资源类型编码。 */
      String type,
      /** 业务对象稳定主键。 */
      String resourceId,
      /** 受让主体类别。 */
      SubjectType subjectType,
      /** 用户、角色、机构或部门主键。 */
      String subjectId) {}

  /** 授权列表按关系聚合，动作按稳定编码排列。 */
  record Row(
      /** 业务对象稳定主键。 */
      String resourceId,
      /** 受让主体类别。 */
      SubjectType subjectType,
      /** 用户、角色、机构或部门主键。 */
      String subjectId,
      /** 当前视角下的展示名称。 */
      String name,
      /** 该关系上的动作集合。 */
      String actions) {}

  /** 固定角色或固定对象，二者必须且只能指定一个。 */
  record Filter(
      /** 已登记资源类型编码。 */
      String type,
      /** 固定的角色，资源视角为空。 */
      String roleId,
      /** 业务对象稳定主键。 */
      String resourceId,
      /** 页码，从一开始。 */
      int pageNum,
      /** 当前页容量。 */
      int pageSize) {}

  /** 受信的当前账号和接口，不允许反序列化请求构造。 */
  record Access(
      /** 当前认证账号标识。 */
      String userId,
      /** 已登记资源类型编码。 */
      String type,
      /** 业务对象稳定主键。 */
      String resourceId,
      /** 由业务方法确定的动作。 */
      String action,
      /** 受保护接口的 HTTP 方法。 */
      String method,
      /** 已登记的 MVC 模板。 */
      String path) {}

  /**
   * @param access 目标操作
   * @return 在接口资格内命中的主体来源
   */
  Set<String> sources(Access access);

  /**
   * @param filter 查询方向
   * @return 关系分页
   */
  PageResult<Row> page(Filter filter);

  /**
   * @param target 目标关系
   * @return 当前动作
   */
  Set<String> actions(Target target);

  /**
   * @param target 目标主体
   * @return 是否允许新增授权
   */
  boolean active(Target target);

  /**
   * @param userId 操作者标识
   * @param target 受让主体
   * @return 操作者是否属于该主体
   */
  boolean includes(String userId, Target target);

  /**
   * @param target 目标关系
   * @param added 新增动作
   * @param removed 删除动作
   * @param actor 操作者
   */
  void change(Target target, Set<String> added, Set<String> removed, String actor);
}
