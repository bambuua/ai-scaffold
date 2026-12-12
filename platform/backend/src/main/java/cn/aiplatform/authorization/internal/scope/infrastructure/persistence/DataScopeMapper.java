package cn.aiplatform.authorization.internal.scope.infrastructure.persistence;

import cn.aiplatform.authorization.internal.scope.application.ScopeStore;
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
   * 批量插入同一角色的新增差集，主键由数据库逐行生成。
   *
   * @param roleId 角色标识
   * @param rules 新增差集
   * @param actor 操作者
   * @return 插入条数
   */
  @org.apache.ibatis.annotations.Insert(
      """
  <script>
    INSERT INTO sys_role_data_scope(id,role_id,resource_type,scope_kind,anchor_id,include_descendants,created_by) VALUES
    <foreach collection="rules" item="r" separator=",">
      (UUID(),#{roleId},#{r.resourceType},#{r.scopeKind},#{r.anchorId},#{r.includeDescendants},#{actor})
    </foreach>
  </script>
  """)
  int add(
      @Param("roleId") String roleId,
      @Param("rules") List<DataScopeRule> rules,
      @Param("actor") String actor);

  /**
   * 用完整唯一键删除，防止误删同一目标的其他资源或层级关系。
   *
   * @param roleId 角色标识
   * @param rules 删除差集
   * @return 删除条数
   */
  @Delete(
      """
  <script>
    DELETE FROM sys_role_data_scope WHERE role_id=#{roleId}
      AND (resource_type,scope_kind,anchor_id,include_descendants) IN
    <foreach collection="rules" item="r" open="(" close=")" separator=",">
      (#{r.resourceType},#{r.scopeKind},#{r.anchorId},#{r.includeDescendants})
    </foreach>
  </script>
  """)
  int remove(@Param("roleId") String roleId, @Param("rules") List<DataScopeRule> rules);

  /**
   * 仅允许三类固定目标，锁定启用行直到当前事务提交。
   *
   * @param type 锚点类别
   * @param ids 待验证的标识
   * @return 有效目标标识
   */
  @Select(
      """
  <script>
    SELECT id FROM
    <choose>
      <when test="type == 'INSTITUTION'">sys_institution</when>
      <when test="type == 'DEPARTMENT'">sys_department</when>
      <otherwise>sys_user</otherwise>
    </choose>
    WHERE status='ACTIVE' AND id IN
    <foreach collection="ids" item="id" open="(" close=")" separator=",">#{id}</foreach>
    ORDER BY id FOR SHARE
  </script>
  """)
  List<String> activeIds(@Param("type") String type, @Param("ids") java.util.Set<String> ids);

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
   * 从授权关系出发保留失效对象，禁止通过请求的对象编号越过角色边界。
   *
   * @param page 数据库分页
   * @param roleId 角色标识
   * @param f 完整分组键与筛选条件
   * @return 目标资料页
   */
  @Select(
      """
  <script>
  SELECT * FROM (
    SELECT s.anchor_id AS id,
    <choose>
    <when test="f.scopeKind.name() == 'INSTANCE'">
      u.display_name AS name,u.username AS code,i.name AS institution,d.name AS department,u.status
      FROM sys_role_data_scope s LEFT JOIN sys_user u ON u.id=s.anchor_id
      LEFT JOIN sys_institution i ON i.id=u.institution_id LEFT JOIN sys_department d ON d.id=u.department_id
    </when>
    <when test="f.scopeKind.name() == 'DEPARTMENT'">
      d.name,d.code,i.name AS institution,p.name AS department,d.status
      FROM sys_role_data_scope s LEFT JOIN sys_department d ON d.id=s.anchor_id
      LEFT JOIN sys_department p ON p.id=d.parent_id LEFT JOIN sys_institution i ON i.id=d.institution_id
    </when>
    <otherwise>
      i.name,i.code,p.name AS institution,NULL AS department,i.status
      FROM sys_role_data_scope s LEFT JOIN sys_institution i ON i.id=s.anchor_id
      LEFT JOIN sys_institution p ON p.id=i.parent_id
    </otherwise>
    </choose>
    WHERE s.role_id=#{roleId} AND s.resource_type=#{f.resourceType}
      AND s.scope_kind=#{f.scopeKind} AND s.include_descendants=#{f.includeDescendants}
    <if test="f.institutionId != null">AND i.id=#{f.institutionId}</if>
    <if test="f.departmentId != null and f.scopeKind.name() == 'INSTANCE'">AND d.id=#{f.departmentId}</if>
    <if test="!f.excluded.isEmpty()">AND s.anchor_id NOT IN
      <foreach collection="f.excluded" item="id" open="(" close=")" separator=",">#{id}</foreach>
    </if>
  ) members
  <if test="f.keyword.length()>0">WHERE LOCATE(#{f.keyword},name)>0 OR LOCATE(LOWER(#{f.keyword}),LOWER(CONVERT(code USING utf8mb4)))>0</if>
  ORDER BY name,id
  </script>
  """)
  com.baomidou.mybatisplus.core.metadata.IPage<ScopeStore.Member> members(
      com.baomidou.mybatisplus.extension.plugins.pagination.Page<ScopeStore.Member> page,
      @Param("roleId") String roleId,
      @Param("f") ScopeStore.MemberFilter f);

  /**
   * 在角色退役事务中清除范围规则。
   *
   * @param roleId 角色ID
   */
  @Delete("DELETE FROM sys_role_data_scope WHERE role_id=#{roleId}")
  void deleteForRole(@Param("roleId") String roleId);
}
