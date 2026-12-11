package cn.aiplatform.authorization.internal.scope.infrastructure.persistence;

import cn.aiplatform.authorization.internal.scope.domain.DataScopeRule;
import cn.aiplatform.authorization.internal.scope.domain.DataScopeRule.ResourceType;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 数据范围关系持久化，查询时在同一角色内匹配接口和规则。 */
@Mapper
public interface DataScopeMapper {
  /**
   * @param id 角色ID
   * @return 显式开放的资源类型
   */
  @Select("SELECT resource_type FROM sys_role_open_scope WHERE role_id=#{id}")
  List<ResourceType> openTypes(@Param("id") String id);

  /**
   * @param id 角色ID
   */
  @Delete("DELETE FROM sys_role_open_scope WHERE role_id=#{id}")
  void clearOpen(@Param("id") String id);

  /**
   * @param id 角色ID
   * @param type 新开放资源类型
   */
  @org.apache.ibatis.annotations.Insert(
      "INSERT INTO sys_role_open_scope(role_id,resource_type) VALUES(#{id},#{type})")
  void addOpen(@Param("id") String id, @Param("type") ResourceType type);

  /**
   * @param userId 可信用户ID
   * @param method HTTP方法
   * @param path MVC路径模板
   * @param type 资源类型
   * @return 同角色开放授权是否存在
   */
  @Select(
      cn.aiplatform.authorization.internal.organization.infrastructure.persistence.EffectiveRoleSql
              .SOURCES
          + """
       SELECT EXISTS(SELECT 1 FROM effective_roles u
      JOIN sys_role r ON r.id=u.role_id AND r.status='ENABLED' AND r.deleted_at IS NULL
      JOIN sys_role_api g ON g.role_id=r.id
      JOIN sys_api_resource a ON a.id=g.api_id AND a.enabled=TRUE
      JOIN sys_role_open_scope s ON s.role_id=r.id
      WHERE u.user_id=#{userId} AND a.method=#{method} AND a.path=#{path} AND s.resource_type=#{type})
      """)
  boolean openFor(
      @Param("userId") String userId,
      @Param("method") String method,
      @Param("path") String path,
      @Param("type") ResourceType type);

  /**
   * 查询管理员预览，只有固定枚举可选择表，条件由查询包装器绑定。
   *
   * @param page 物理页
   * @param type 固定资源类型
   * @param wrapper 已绑定范围条件
   * @return 示例对象页
   */
  @Select(
      """
      <script>
      <choose>
      <when test="type.name() == 'INSTITUTION'">SELECT id,name FROM sys_institution</when>
      <when test="type.name() == 'DEPARTMENT'">SELECT id,name FROM sys_department</when>
      <otherwise>SELECT id,display_name AS name FROM sys_user</otherwise>
      </choose>
      ${ew.customSqlSegment}
      </script>
      """)
  com.baomidou.mybatisplus.core.metadata.IPage<
          cn.aiplatform.authorization.internal.scope.application.ScopeStore.Example>
      preview(
          com.baomidou.mybatisplus.extension.plugins.pagination.Page<
                  cn.aiplatform.authorization.internal.scope.application.ScopeStore.Example>
              page,
          @Param("type") ResourceType type,
          @Param("ew") com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> wrapper);

  /**
   * 按角色读取完整配置。
   *
   * @param id 角色ID
   * @return 完整范围规则
   */
  @Select(
      "SELECT resource_type,scope_kind,anchor_id,include_descendants FROM sys_role_data_scope WHERE role_id=#{id} ORDER BY resource_type,scope_kind,anchor_id,include_descendants")
  List<DataScopeRule> rules(@Param("id") String id);

  /**
   * 追加一项规则。
   *
   * @param id 规则稳定ID
   * @param roleId 所属角色
   * @param rule 新规则
   * @param actor 操作者
   */
  @org.apache.ibatis.annotations.Insert(
      "INSERT INTO sys_role_data_scope(id,role_id,resource_type,scope_kind,anchor_id,include_descendants,created_by) VALUES(#{id},#{roleId},#{r.resourceType},#{r.scopeKind},#{r.anchorId},#{r.includeDescendants},#{actor})")
  void add(
      @Param("id") String id,
      @Param("roleId") String roleId,
      @Param("r") DataScopeRule rule,
      @Param("actor") String actor);

  /**
   * 只移除变更差集，保留未变更规则的创建记录。
   *
   * @param id 角色ID
   * @param rule 待移除规则
   */
  @Delete(
      "DELETE FROM sys_role_data_scope WHERE role_id=#{id} AND resource_type=#{r.resourceType} AND scope_kind=#{r.scopeKind} AND anchor_id=#{r.anchorId} AND include_descendants=#{r.includeDescendants}")
  void remove(@Param("id") String id, @Param("r") DataScopeRule rule);

  /**
   * 验证指定锚点当前存在并启用。
   *
   * @param type 锚点类型
   * @param id 锚点ID
   * @return 锚点是否启用
   */
  @Select(
      """
      SELECT CASE #{type}
        WHEN 'INSTITUTION' THEN EXISTS(SELECT 1 FROM sys_institution WHERE id=#{id} AND status='ACTIVE')
        WHEN 'DEPARTMENT' THEN EXISTS(SELECT 1 FROM sys_department WHERE id=#{id} AND status='ACTIVE')
        WHEN 'INSTANCE' THEN EXISTS(SELECT 1 FROM sys_user WHERE id=#{id} AND status='ACTIVE')
        ELSE FALSE END
      """)
  boolean activeAnchor(@Param("type") String type, @Param("id") String id);

  /**
   * 读取启用角色对本次精确接口可贡献的规则。
   *
   * @param userId 可信用户ID
   * @param method HTTP方法
   * @param path 已匹配的MVC模板
   * @param type 目标资源类型
   * @return 可参与范围合并的规则，无匹配时为空
   */
  @Select(
      cn.aiplatform.authorization.internal.organization.infrastructure.persistence.EffectiveRoleSql
              .SOURCES
          + """
       SELECT DISTINCT s.resource_type, s.scope_kind, s.anchor_id, s.include_descendants
      FROM effective_roles u
      JOIN sys_role r ON r.id=u.role_id AND r.status='ENABLED' AND r.deleted_at IS NULL
      JOIN sys_role_api g ON g.role_id=r.id
      JOIN sys_api_resource a ON a.id=g.api_id AND a.enabled=TRUE
      JOIN sys_role_data_scope s ON s.role_id=r.id
      WHERE u.user_id=#{userId} AND a.method=#{method} AND a.path=#{path}
        AND s.resource_type=#{type}
      """)
  List<DataScopeRule> matching(
      @Param("userId") String userId,
      @Param("method") String method,
      @Param("path") String path,
      @Param("type") DataScopeRule.ResourceType type);

  /**
   * 在角色退役事务中清除范围规则。
   *
   * @param roleId 角色ID
   */
  @Delete("DELETE FROM sys_role_data_scope WHERE role_id=#{roleId}")
  void deleteForRole(@Param("roleId") String roleId);
}
