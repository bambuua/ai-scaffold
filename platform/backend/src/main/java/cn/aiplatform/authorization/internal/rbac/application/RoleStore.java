package cn.aiplatform.authorization.internal.rbac.application;

import cn.aiplatform.authorization.internal.rbac.domain.Role;
import cn.aiplatform.shared.web.PageResult;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 角色关系权威端口；应用用例不访问Mapper或SQL。 */
public interface RoleStore {
  /** 在菜单结构锁之后取得授权互斥版本。 */
  void lock();

  /**
   * 返回授权版本。
   *
   * @return 当前版本
   */
  long revision();

  /** 增加确实发生变更的授权版本。 */
  void advance();

  /**
   * 读取未删除角色。
   *
   * @param id 角色ID
   * @return 快照或空
   */
  Role find(String id);

  /**
   * 数据库分页资料。
   *
   * @param keyword 名称/编码关键词
   * @param status 可空状态
   * @param kind 可空类型
   * @param pageNum 页码
   * @param pageSize 条数
   * @return 精确分页
   */
  PageResult<Role> page(String keyword, String status, String kind, int pageNum, int pageSize);

  /**
   * 查询引用菜单的角色，COUNT和LIMIT由数据库执行。
   *
   * @param menuId 菜单ID
   * @param pageNum 页码
   * @param pageSize 每页条数
   * @return 角色引用分页
   */
  PageResult<Role> referencing(String menuId, int pageNum, int pageSize);

  /**
   * 插入资料。
   *
   * @param role 新快照
   */
  void insert(Role role);

  /**
   * 按乐观版本更新。
   *
   * @param role 最新快照
   * @param expected 原版本
   */
  void update(Role role, long expected);

  /**
   * 逻辑删除角色并清除内部配置关系。
   *
   * @param id 角色ID
   * @param expected 原版本
   */
  void delete(String id, long expected);

  /**
   * 已配置的菜单集合。
   *
   * @param roleId 角色ID
   * @return 稳定节点ID
   */
  Set<String> menuIds(String roleId);

  /**
   * 已配置的权限集合。
   *
   * @param roleId 角色ID
   * @return 明确权限点
   */
  Set<String> permissionCodes(String roleId);

  /**
   * 一次查询用户有效角色的权限来源，不对每个权限重复读库。
   *
   * @param userId 用户ID
   * @return 明确操作及授予角色
   */
  List<PermissionSource> permissionSources(String userId);

  /** 只读授权来源，不含账号凭据。 */
  record PermissionSource(
      /** 稳定权限代码。 */
      String code,
      /** 来源角色编码。 */
      String roleCode,
      /** 来源角色中文名。 */
      String roleName,
      /** 直接、机构或部门授予。 */
      String sourceType,
      /** 组织节点ID。 */
      String orgId,
      /** 组织覆盖模式。 */
      String coverage,
      /** 授予组织的名称，直接授予时为空。 */
      String orgName) {}

  /**
   * 原子替换角色的菜单与动作关系，调用方已持全局锁。
   *
   * @param roleId 角色ID
   * @param menus 完整菜单ID
   * @param permissions 完整动作编码
   */
  void replacePermissions(String roleId, Set<String> menus, Set<String> permissions);

  /**
   * 用户当前角色，不含隐含管理员。
   *
   * @param userId 用户ID
   * @return 角色ID集合
   */
  Set<String> userRoles(String userId);

  /**
   * 原子替换一个用户的完整角色集合。
   *
   * @param userId 用户ID
   * @param roles 完整角色集合
   */
  void replaceUserRoles(String userId, Set<String> roles);

  /**
   * 批量统计当前页成员，避免每角色一条计数。
   *
   * @param ids 当前页角色ID
   * @return 计数映射
   */
  java.util.Map<String, Long> memberCounts(List<String> ids);

  /**
   * 单角色精确账号定位后的成员分页。
   *
   * @param roleId 角色ID
   * @param userId 可空唯一用户筛选
   * @param pageNum 页码
   * @param pageSize 条数
   * @return 当前关联ID页
   */
  PageResult<String> members(String roleId, String userId, int pageNum, int pageSize);

  /**
   * 一条一致性SQL读取角色、动作及revision。
   *
   * @param userId 普通用户ID
   * @return 当前授权快照
   */
  AccessSnapshot access(String userId);

  /**
   * 用户有效菜单集合。
   *
   * @param userId 普通用户ID
   * @return 启用角色的明确节点ID
   */
  Set<String> visibleMenus(String userId);

  /**
   * 防止发行目录删除仍被引用的点。
   *
   * @return 全部已授点，规模受角色/权限上限约束
   */
  Set<String> grantedCodes();

  /** 一次查询的一致性投影。 */
  record AccessSnapshot(
      /** 有效角色编码。 */
      Set<String> roles,
      /** 多角色明确权限并集。 */
      Set<String> permissions,
      /** 同一查询中的授权版本。 */
      long revision) {}

  /**
   * 批量补充当前页关联的首次授予时间，不改变分页范围。
   *
   * @param roleId 角色ID
   * @param userIds 当前页用户ID
   * @return 用户ID与UTC授予时间
   */
  Map<String, String> joinedTimes(String roleId, List<String> userIds);

  /**
   * 批量判断当前候选是否已经关联，避免前端逐用户查询。
   *
   * @param roleId 角色ID
   * @param userIds 最多100个候选ID
   * @return 已有关联的用户ID
   */
  Set<String> existingMembers(String roleId, Set<String> userIds);
}
