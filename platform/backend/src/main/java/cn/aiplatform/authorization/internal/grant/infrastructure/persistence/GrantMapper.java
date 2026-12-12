package cn.aiplatform.authorization.internal.grant.infrastructure.persistence;

import cn.aiplatform.authorization.internal.grant.application.GrantStore.Access;
import cn.aiplatform.authorization.internal.grant.application.GrantStore.Filter;
import cn.aiplatform.authorization.internal.grant.application.GrantStore.Row;
import cn.aiplatform.authorization.internal.grant.application.GrantStore.Target;
import cn.aiplatform.authorization.internal.organization.infrastructure.persistence.EffectiveRoleSql;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.Set;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 同一角色必须持有精确接口与角色授权。直接主体也需具备合格接口。 */
@Mapper
public interface GrantMapper {
  /** 仅匹配完整关系键。 */
  String TARGET =
      " resource_type=#{t.type} AND resource_id=#{t.resourceId} AND subject_type=#{t.subjectType} AND subject_id=#{t.subjectId} ";

  /**
   * @param userId 当前账号
   * @param a 受信动作
   * @return 授权来源
   */
  @Select(
      EffectiveRoleSql.SOURCES
          + """
    SELECT DISTINCT g.subject_type FROM member m
    JOIN effective_roles e ON e.user_id=m.id
    JOIN sys_role r ON r.id=e.role_id AND r.status='ENABLED' AND r.deleted_at IS NULL
    JOIN sys_role_api ra ON ra.role_id=r.id
    JOIN sys_api_resource api ON api.id=ra.api_id AND api.enabled=TRUE
    JOIN sys_role_permission rp ON rp.role_id=r.id AND rp.permission_code=api.permission_code
    JOIN sys_resource_grant g ON g.resource_type=#{a.type} AND g.resource_id=#{a.resourceId}
    WHERE api.method=#{a.method} AND api.path=#{a.path} AND g.action_code=#{a.action}
      AND ((g.subject_type='ROLE' AND g.subject_id=r.id)
        OR (g.subject_type='USER' AND g.subject_id=m.id)
        OR (g.subject_type='INSTITUTION' AND g.subject_id=m.institution_id)
        OR (g.subject_type='DEPARTMENT' AND g.subject_id=m.department_id))
    """)
  Set<String> sources(@Param("userId") String userId, @Param("a") Access a);

  /**
   * @param userId 当前账号
   * @param t 受让目标
   * @return 当前主体是否属于目标，包含组织授角
   */
  @Select(
      EffectiveRoleSql.SOURCES
          + """
    SELECT EXISTS(SELECT 1 FROM member m WHERE CASE #{t.subjectType}
      WHEN 'ROLE' THEN EXISTS(SELECT 1 FROM effective_roles WHERE role_id=#{t.subjectId})
      WHEN 'USER' THEN m.id=#{t.subjectId}
      WHEN 'INSTITUTION' THEN m.institution_id=#{t.subjectId}
      WHEN 'DEPARTMENT' THEN m.department_id=#{t.subjectId}
      ELSE TRUE END)
    """)
  boolean includes(@Param("userId") String userId, @Param("t") Target t);

  /**
   * @param page 数据库分页
   * @param f 固定一侧关系
   * @return 另一侧主体与动作
   */
  @Select(
      """
    <script>
    SELECT g.resource_id,g.subject_type,g.subject_id,
      MAX(COALESCE(r.name,u.display_name,i.name,d.name)) AS name,
      GROUP_CONCAT(g.action_code ORDER BY g.action_code) AS actions
    FROM sys_resource_grant g
    LEFT JOIN sys_role r ON g.subject_type='ROLE' AND r.id=g.subject_id
    LEFT JOIN sys_user u ON g.subject_type='USER' AND u.id=g.subject_id
    LEFT JOIN sys_institution i ON g.subject_type='INSTITUTION' AND i.id=g.subject_id
    LEFT JOIN sys_department d ON g.subject_type='DEPARTMENT' AND d.id=g.subject_id
    WHERE g.resource_type=#{f.type}
    <choose><when test="f.roleId!=null">AND g.subject_type='ROLE' AND g.subject_id=#{f.roleId}</when>
    <otherwise>AND g.resource_id=#{f.resourceId}</otherwise></choose>
    GROUP BY g.resource_id,g.subject_type,g.subject_id
    ORDER BY g.resource_id,g.subject_type,g.subject_id
    </script>
    """)
  Page<Row> page(Page<Row> page, @Param("f") Filter f);

  /**
   * @param t 关系键
   * @return 已授权动作集合
   */
  @Select("SELECT action_code FROM sys_resource_grant WHERE " + TARGET)
  Set<String> actions(@Param("t") Target t);

  /**
   * @param t 新增授权的目标
   * @return 有效主体标识，锁定至授权提交
   */
  @Select(
      """
    <script>
    SELECT id FROM
    <choose>
      <when test="t.subjectType.name()=='ROLE'">sys_role WHERE kind='CUSTOM' AND status='ENABLED' AND deleted_at IS NULL</when>
      <when test="t.subjectType.name()=='INSTITUTION'">sys_institution WHERE status='ACTIVE'</when>
      <when test="t.subjectType.name()=='DEPARTMENT'">sys_department WHERE status='ACTIVE'</when>
      <otherwise>sys_user WHERE status='ACTIVE'</otherwise>
    </choose>
    AND id=#{t.subjectId} FOR SHARE
    </script>
    """)
  String active(@Param("t") Target t);

  /**
   * @param t 关系键
   * @param codes 新动作
   * @param actor 操作者
   */
  @Insert(
      """
    <script>
    INSERT INTO sys_resource_grant(id,resource_type,resource_id,subject_type,subject_id,action_code,created_by) VALUES
    <foreach collection="codes" item="c" separator=",">
    (UUID(),#{t.type},#{t.resourceId},#{t.subjectType},#{t.subjectId},#{c},#{actor})
    </foreach>
    </script>
    """)
  void add(@Param("t") Target t, @Param("codes") Set<String> codes, @Param("actor") String actor);

  /**
   * @param t 关系键
   * @param codes 待撤销动作
   */
  @Delete(
      "<script>DELETE FROM sys_resource_grant WHERE "
          + TARGET
          + " AND action_code IN <foreach collection='codes' item='c' open='(' close=')' separator=','>#{c}</foreach></script>")
  void remove(@Param("t") Target t, @Param("codes") Set<String> codes);
}
