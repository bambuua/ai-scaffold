package cn.aiplatform.authorization.internal.rbac.infrastructure.persistence;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/** 资料CRUD使用MyBatis-Plus，不在应用层拼SQL。 */
@Mapper
public interface RoleMapper extends BaseMapper<RoleEntity> {
  /**
   * 同模块菜单引用，分页插件负责计数和数据库分页。
   *
   * @param page 分页配置
   * @param menuId 绑定参数，禁止拼接SQL
   * @return 当前引用角色页
   */
  @org.apache.ibatis.annotations.Select(
      "SELECT r.* FROM sys_role r JOIN sys_role_menu m ON m.role_id=r.id WHERE m.menu_id=#{menuId} AND r.deleted_at IS NULL ORDER BY r.name,r.id")
  com.baomidou.mybatisplus.core.metadata.IPage<RoleEntity> referencing(
      com.baomidou.mybatisplus.extension.plugins.pagination.Page<RoleEntity> page,
      @org.apache.ibatis.annotations.Param("menuId") String menuId);
}
