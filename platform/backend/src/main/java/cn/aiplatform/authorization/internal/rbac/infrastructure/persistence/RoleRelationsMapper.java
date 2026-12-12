package cn.aiplatform.authorization.internal.rbac.infrastructure.persistence;

import java.util.List;
import java.util.Set;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 角色关系SQL集中边界；参数绑定与批量语句由MyBatis处理。 */
@Mapper
public interface RoleRelationsMapper {
  /**
   * @param id 退役角色ID
   */
  @Delete("DELETE FROM sys_role_open_scope WHERE role_id=#{id}")
  void deleteOpenScopes(@Param("id") String id);

  /**
   * 角色退役时清除实例授权。
   *
   * @param id 角色ID
   */
  @Delete("DELETE FROM sys_resource_grant WHERE subject_type='ROLE' AND subject_id=#{id}")
  void deleteResourceGrants(@Param("id") String id);

  /**
   * @param id 退役角色标识
   */
  @Delete("DELETE FROM sys_role_data_scope WHERE role_id=#{id}")
  void deleteDataScopes(@Param("id") String id);

  /**
   * 删除逻辑退役角色的精确接口关系。
   *
   * @param id 角色ID
   */
  @Delete("DELETE FROM sys_role_api WHERE role_id=#{id}")
  void deleteApis(@Param("id") String id);

  /**
   * 批量读取有效角色的操作来源。
   *
   * @param userId 绑定的用户ID
   * @return 明确权限及来源角色
   */
  @Select(
      cn.aiplatform.authorization.internal.organization.infrastructure.persistence.EffectiveRoleSql
              .SOURCES
          + " SELECT p.permission_code AS code,r.code AS role_code,r.name AS role_name,u.source_type,u.org_id,u.coverage,COALESCE(i.name,d.name) AS org_name FROM effective_sources u JOIN sys_role r ON r.id=u.role_id LEFT JOIN sys_institution i ON u.source_type='INSTITUTION' AND i.id=u.org_id LEFT JOIN sys_department d ON u.source_type='DEPARTMENT' AND d.id=u.org_id JOIN sys_role_permission p ON p.role_id=r.id WHERE u.user_id=#{userId} AND r.deleted_at IS NULL AND r.status='ENABLED' ORDER BY p.permission_code,r.code")
  List<cn.aiplatform.authorization.internal.rbac.application.RoleStore.PermissionSource>
      permissionSources(@Param("userId") String userId);

  /**
   * 锁定全局授权版本，必须在菜单锁之后。
   *
   * @return 当前版本
   */
  @Select("SELECT revision FROM sys_authorization_state WHERE id=1 FOR UPDATE")
  long lockState();

  /**
   * 读取当前授权版本。
   *
   * @return 当前版本
   */
  @Select("SELECT revision FROM sys_authorization_state WHERE id=1")
  long revision();

  /** 增加同事务授权版本。 */
  @Update("UPDATE sys_authorization_state SET revision=revision+1 WHERE id=1")
  void advance();

  /**
   * 读取角色菜单。
   *
   * @param id 角色ID
   * @return 节点ID列表
   */
  @Select("SELECT menu_id FROM sys_role_menu WHERE role_id=#{id}")
  List<String> menuIds(@Param("id") String id);

  /**
   * 读取角色动作。
   *
   * @param id 角色ID
   * @return 权限列表
   */
  @Select("SELECT permission_code FROM sys_role_permission WHERE role_id=#{id}")
  List<String> permissions(@Param("id") String id);

  /**
   * 读取用户角色。
   *
   * @param id 用户ID
   * @return 角色ID列表
   */
  @Select("SELECT role_id FROM sys_user_role WHERE user_id=#{id}")
  List<String> userRoles(@Param("id") String id);

  /**
   * 替换前删除菜单关系。
   *
   * @param id 角色ID
   */
  @Delete("DELETE FROM sys_role_menu WHERE role_id=#{id}")
  void deleteMenus(@Param("id") String id);

  /**
   * 替换前删除动作关系。
   *
   * @param id 角色ID
   */
  @Delete("DELETE FROM sys_role_permission WHERE role_id=#{id}")
  void deletePermissions(@Param("id") String id);

  /**
   * 替换前删除用户角色。
   *
   * @param id 用户ID
   */
  @Delete("DELETE FROM sys_user_role WHERE user_id=#{id}")
  void deleteUserRoles(@Param("id") String id);

  /**
   * 批量写入菜单。
   *
   * @param id 角色ID
   * @param values 非空节点集合
   * @param actor 可信操作主体
   */
  @Insert(
      "<script>INSERT INTO sys_role_menu(role_id,menu_id,created_by) VALUES <foreach collection=\"values\" item=\"v\" separator=\",\">(#{id},#{v},#{actor})</foreach></script>")
  void insertMenus(
      @Param("id") String id, @Param("values") Set<String> values, @Param("actor") String actor);

  /**
   * 批量写入动作。
   *
   * @param id 角色ID
   * @param values 非空动作集合
   * @param actor 可信操作主体
   */
  @Insert(
      "<script>INSERT INTO sys_role_permission(role_id,permission_code,created_by) VALUES <foreach collection=\"values\" item=\"v\" separator=\",\">(#{id},#{v},#{actor})</foreach></script>")
  void insertPermissions(
      @Param("id") String id, @Param("values") Set<String> values, @Param("actor") String actor);

  /**
   * 批量写入用户角色。
   *
   * @param id 用户ID
   * @param values 非空角色集合
   * @param actor 可信操作主体
   */
  @Insert(
      "<script>INSERT INTO sys_user_role(user_id,role_id,created_by) VALUES <foreach collection=\"values\" item=\"v\" separator=\",\">(#{id},#{v},#{actor})</foreach></script>")
  void insertUserRoles(
      @Param("id") String id, @Param("values") Set<String> values, @Param("actor") String actor);

  /**
   * 当前页批量计数。
   *
   * @param ids 非空角色集合
   * @return 非零成员计数
   */
  @Select(
      "<script>SELECT role_id,COUNT(*) AS members FROM sys_user_role WHERE role_id IN <foreach collection=\"ids\" item=\"id\" open=\"(\" close=\")\" separator=\",\">#{id}</foreach> GROUP BY role_id</script>")
  List<MemberCount> counts(@Param("ids") List<String> ids);

  /**
   * 成员数据库COUNT与LIMIT。
   *
   * @param page MyBatis-Plus分页
   * @param roleId 角色ID
   * @param userId 可空精确用户筛选
   * @return 当前页ID及总数
   */
  @Select(
      "<script>SELECT user_id FROM sys_user_role WHERE role_id=#{roleId}<if test=\"userId != null\"> AND user_id=#{userId}</if> ORDER BY created_at,user_id</script>")
  com.baomidou.mybatisplus.core.metadata.IPage<String> members(
      com.baomidou.mybatisplus.extension.plugins.pagination.Page<String> page,
      @Param("roleId") String roleId,
      @Param("userId") String userId);

  /**
   * 单语句一致性授权快照，禁止将权限塞进Session。
   *
   * @param userId 普通用户ID
   * @return 角色/动作/版本投影
   */
  @Select(
      cn.aiplatform.authorization.internal.organization.infrastructure.persistence.EffectiveRoleSql
              .SOURCES
          + " SELECT s.revision,r.code AS role_code,p.permission_code FROM sys_authorization_state s LEFT JOIN effective_roles u ON u.user_id=#{userId} LEFT JOIN sys_role r ON r.id=u.role_id AND r.deleted_at IS NULL AND r.status='ENABLED' LEFT JOIN sys_role_permission p ON p.role_id=r.id WHERE s.id=1")
  List<AccessRow> access(@Param("userId") String userId);

  /**
   * 启用角色的可见节点。
   *
   * @param userId 普通用户ID
   * @return 明确节点集合
   */
  @Select(
      cn.aiplatform.authorization.internal.organization.infrastructure.persistence.EffectiveRoleSql
              .SOURCES
          + " SELECT DISTINCT m.menu_id FROM effective_roles u JOIN sys_role r ON r.id=u.role_id AND r.deleted_at IS NULL AND r.status='ENABLED' JOIN sys_role_menu m ON m.role_id=r.id WHERE u.user_id=#{userId}")
  List<String> visibleMenus(@Param("userId") String userId);

  /**
   * 发行兼容检查。
   *
   * @return 当前已授动作
   */
  @Select("SELECT DISTINCT permission_code FROM sys_role_permission")
  List<String> grantedCodes();

  /** 当前页成员数投影。 */
  record MemberCount(
      /** 角色ID。 */
      String roleId,
      /** 成员数。 */
      long members) {}

  /** 同一SQL中的一致性行。 */
  record AccessRow(
      /** 授权版本。 */
      long revision,
      /** 有效角色编码，可空。 */
      String roleCode,
      /** 有效点，可空。 */
      String permissionCode) {}

  /**
   * 只删除本次撤销的关联，保留其他关联的原始创建时间。
   *
   * @param id 关联主体ID
   * @param values 非空待撤销键集合
   */
  @Delete(
      "<script>DELETE FROM sys_role_menu WHERE role_id=#{id} AND menu_id IN <foreach collection=\"values\" item=\"v\" open=\"(\" close=\")\" separator=\",\">#{v}</foreach></script>")
  void removeMenuEntries(@Param("id") String id, @Param("values") Set<String> values);

  /**
   * 只删除本次撤销的关联，保留其他关联的原始创建时间。
   *
   * @param id 关联主体ID
   * @param values 非空待撤销键集合
   */
  @Delete(
      "<script>DELETE FROM sys_role_permission WHERE role_id=#{id} AND permission_code IN <foreach collection=\"values\" item=\"v\" open=\"(\" close=\")\" separator=\",\">#{v}</foreach></script>")
  void removePermissionEntries(@Param("id") String id, @Param("values") Set<String> values);

  /**
   * 只删除本次撤销的关联，保留其他关联的原始创建时间。
   *
   * @param id 关联主体ID
   * @param values 非空待撤销键集合
   */
  @Delete(
      "<script>DELETE FROM sys_user_role WHERE user_id=#{id} AND role_id IN <foreach collection=\"values\" item=\"v\" open=\"(\" close=\")\" separator=\",\">#{v}</foreach></script>")
  void removeUserRoleEntries(@Param("id") String id, @Param("values") Set<String> values);

  /**
   * 当前页有界查询授予时间。
   *
   * @param roleId 角色ID
   * @param ids 非空当前页用户集合
   * @return 关联时间投影
   */
  @Select(
      "<script>SELECT user_id,created_at FROM sys_user_role WHERE role_id=#{roleId} AND user_id IN <foreach collection=\"ids\" item=\"id\" open=\"(\" close=\")\" separator=\",\">#{id}</foreach></script>")
  List<MembershipTime> joinedTimes(@Param("roleId") String roleId, @Param("ids") List<String> ids);

  /** 关联时间来自关系表，不使用用户更新时间冒充。 */
  record MembershipTime(
      /** 用户ID。 */
      String userId,
      /** 首次建立关联的UTC时间。 */
      java.time.LocalDateTime createdAt) {}

  /**
   * 当前候选的已有关系，一条批量SQL。
   *
   * @param roleId 角色ID
   * @param ids 非空候选ID
   * @return 已关联ID
   */
  @Select(
      "<script>SELECT user_id FROM sys_user_role WHERE role_id=#{roleId} AND user_id IN <foreach collection=\"ids\" item=\"id\" open=\"(\" close=\")\" separator=\",\">#{id}</foreach></script>")
  List<String> existingMembers(@Param("roleId") String roleId, @Param("ids") Set<String> ids);
}
