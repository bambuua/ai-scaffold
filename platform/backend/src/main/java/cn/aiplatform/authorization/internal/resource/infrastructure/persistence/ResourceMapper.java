package cn.aiplatform.authorization.internal.resource.infrastructure.persistence;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 精确接口关系SQL；所有值参数绑定，调用方持有统一授权锁。 */
@Mapper
public interface ResourceMapper extends BaseMapper<ApiEntity> {
  /**
   * @param userId 可信用户ID
   * @return 方法和模板组成的接口键
   */
  @Select(
      cn.aiplatform.authorization.internal.organization.infrastructure.persistence.EffectiveRoleSql
              .SOURCES
          + " SELECT DISTINCT CONCAT(a.method,' ',a.path) FROM effective_roles u JOIN sys_role r ON r.id=u.role_id AND r.status='ENABLED' AND r.deleted_at IS NULL JOIN sys_role_api g ON g.role_id=r.id JOIN sys_api_resource a ON a.id=g.api_id AND a.enabled=TRUE")
  List<String> grantedEndpoints(@Param("userId") String userId);

  /**
   * @return 全部建议关联，仅作候选复制，不参与接口授权判定
   */
  @Select("SELECT menu_id,api_id FROM sys_menu_api")
  List<MenuBinding> menuBindings();

  /** 菜单建议关联的持久化投影。 */
  record MenuBinding(
      /** 页面或按钮ID。 */
      String menuId,
      /** 精确接口ID。 */
      String apiId) {}

  /**
   * @return 首次迁移锁定状态
   */
  @Select("SELECT initialized FROM sys_api_catalog_state WHERE id=1 FOR UPDATE")
  boolean initialized();

  /** 首次迁移成功后标记。 */
  @Update("UPDATE sys_api_catalog_state SET initialized=TRUE WHERE id=1")
  void complete();

  /** 首次从原角色动作复制精确接口，保留已有授权边界。 */
  @Insert(
      "INSERT IGNORE INTO sys_role_api(role_id,api_id) SELECT p.role_id,a.id FROM sys_role_permission p JOIN sys_api_resource a ON a.permission_code=p.permission_code")
  void migrateLegacy();

  /** 首次复制旧页面/按钮的动作接口作为建议，不持续联动角色。 */
  @Insert(
      "INSERT IGNORE INTO sys_menu_api(menu_id,api_id) SELECT n.id,a.id FROM sys_menu_node n JOIN sys_api_resource a ON a.permission_code=n.permission_code WHERE n.deleted_at IS NULL AND n.type IN ('PAGE','BUTTON')")
  void migrateBindings();

  /**
   * @param id 角色ID
   * @return 精确接口ID
   */
  @Select("SELECT api_id FROM sys_role_api WHERE role_id=#{id}")
  List<String> roleApis(@Param("id") String id);

  /**
   * @param id 菜单ID
   * @return 建议接口ID
   */
  @Select("SELECT api_id FROM sys_menu_api WHERE menu_id=#{id}")
  List<String> menuApis(@Param("id") String id);

  /**
   * @param id 角色ID
   * @param values 待删除的差异集合
   */
  @Delete(
      "<script>DELETE FROM sys_role_api WHERE role_id=#{id} AND api_id IN <foreach collection='values' item='v' open='(' close=')' separator=','>#{v}</foreach></script>")
  void removeRole(@Param("id") String id, @Param("values") Set<String> values);

  /**
   * @param id 角色ID
   * @param values 待增加的差异集合
   */
  @Insert(
      "<script>INSERT INTO sys_role_api(role_id,api_id) VALUES <foreach collection='values' item='v' separator=','>(#{id},#{v})</foreach></script>")
  void addRole(@Param("id") String id, @Param("values") Set<String> values);

  /**
   * @param id 菜单ID
   * @param values 待删除的差异集合
   */
  @Delete(
      "<script>DELETE FROM sys_menu_api WHERE menu_id=#{id} AND api_id IN <foreach collection='values' item='v' open='(' close=')' separator=','>#{v}</foreach></script>")
  void removeMenu(@Param("id") String id, @Param("values") Set<String> values);

  /**
   * @param id 菜单ID
   * @param values 待增加的差异集合
   */
  @Insert(
      "<script>INSERT INTO sys_menu_api(menu_id,api_id) VALUES <foreach collection='values' item='v' separator=','>(#{id},#{v})</foreach></script>")
  void addMenu(@Param("id") String id, @Param("values") Set<String> values);

  /**
   * @param userId 用户ID
   * @param method HTTP方法
   * @param path MVC模板
   * @return 是否存在有效授权
   */
  @Select(
      cn.aiplatform.authorization.internal.organization.infrastructure.persistence.EffectiveRoleSql
              .SOURCES
          + " SELECT EXISTS(SELECT 1 FROM effective_roles u JOIN sys_role r ON r.id=u.role_id JOIN sys_role_api g ON g.role_id=r.id JOIN sys_api_resource a ON a.id=g.api_id WHERE u.user_id=#{userId} AND r.status='ENABLED' AND r.deleted_at IS NULL AND a.enabled=TRUE AND a.method=#{method} AND a.path=#{path})")
  boolean allowed(
      @Param("userId") String userId, @Param("method") String method, @Param("path") String path);
}
