package cn.aiplatform.authorization.internal.organization.infrastructure.persistence;

import cn.aiplatform.authorization.internal.organization.application.OrganizationGrantStore.Member;
import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant;
import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant.Coverage;
import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant.OrgType;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** SQL绑定组织、角色及版本参数。 */
@Mapper
public interface OrganizationGrantMapper {
  /**
   * @param type 组织类型
   * @param id 组织锚点
   * @return 是否存在待撤销引用
   */
  @Select("SELECT EXISTS(SELECT 1 FROM sys_org_role_grant WHERE org_type=#{type} AND org_id=#{id})")
  boolean orgReferenced(@Param("type") OrgType type, @Param("id") String id);

  /** 有序投影与领域记录一致。 */
  String VIEW =
      "SELECT g.id,g.org_type,g.org_id,g.role_id,r.name AS role_name,g.coverage,g.status,g.version,g.updated_at,g.updated_by FROM sys_org_role_grant g JOIN sys_role r ON r.id=g.role_id ";

  /**
   * @param page 数据库页参数
   * @param type 组织类型
   * @param orgId 组织ID
   * @return 授予记录物理分页
   */
  @Select(VIEW + "WHERE g.org_type=#{type} AND g.org_id=#{orgId} ORDER BY r.name,g.id")
  IPage<OrganizationGrant> page(
      IPage<OrganizationGrant> page, @Param("type") OrgType type, @Param("orgId") String orgId);

  /**
   * @param page 数据库页参数
   * @param type 组织类型
   * @param orgId 锚点ID
   * @param coverage 覆盖方式
   * @return 当前可覆盖成员分页
   */
  @Select(
      """
      <script>
      WITH RECURSIVE org_nodes(id) AS (
        <choose>
          <when test="type.name() == 'INSTITUTION'">
            SELECT id FROM sys_institution WHERE id=#{orgId} AND status='ACTIVE'
            UNION DISTINCT SELECT n.id FROM sys_institution n JOIN org_nodes p ON n.parent_id=p.id
            WHERE n.status='ACTIVE' AND #{coverage}='SUBTREE'
          </when>
          <otherwise>
            SELECT id FROM sys_department WHERE id=#{orgId} AND status='ACTIVE'
            UNION DISTINCT SELECT n.id FROM sys_department n JOIN org_nodes p ON n.parent_id=p.id
            WHERE n.status='ACTIVE' AND #{coverage}='SUBTREE'
          </otherwise>
        </choose>
      )
      SELECT u.id,u.display_name AS name FROM sys_user u
      JOIN org_nodes n ON n.id=<choose><when test="type.name() == 'INSTITUTION'">u.institution_id</when><otherwise>u.department_id</otherwise></choose>
      JOIN sys_institution i ON i.id=u.institution_id AND i.status='ACTIVE'
      LEFT JOIN sys_department d ON d.id=u.department_id AND d.institution_id=u.institution_id
      WHERE u.status='ACTIVE' AND (u.department_id IS NULL OR d.status='ACTIVE') ORDER BY u.id
      </script>
      """)
  IPage<Member> preview(
      IPage<Member> page,
      @Param("type") OrgType type,
      @Param("orgId") String orgId,
      @Param("coverage") Coverage coverage);

  /**
   * @param id 授予ID
   * @return 现值或空
   */
  @Select(VIEW + "WHERE g.id=#{id}")
  OrganizationGrant find(@Param("id") String id);

  /**
   * @param g 待新增授予
   */
  @Insert(
      "INSERT INTO sys_org_role_grant(id,org_type,org_id,role_id,coverage,status,created_by,updated_by) VALUES(#{g.id},#{g.orgType},#{g.orgId},#{g.roleId},#{g.coverage},#{g.status},#{g.updatedBy},#{g.updatedBy})")
  void insert(@Param("g") OrganizationGrant g);

  /**
   * @param g 授予更新内容
   * @param expected 原版本
   * @return 是否命中原版本
   */
  @Update(
      "UPDATE sys_org_role_grant SET coverage=#{g.coverage},status=#{g.status},updated_by=#{g.updatedBy},version=version+1 WHERE id=#{g.id} AND version=#{expected}")
  int update(@Param("g") OrganizationGrant g, @Param("expected") long expected);

  /**
   * @param id 授予ID
   * @param expected 原版本
   * @return 是否命中原版本
   */
  @Delete("DELETE FROM sys_org_role_grant WHERE id=#{id} AND version=#{expected}")
  int delete(@Param("id") String id, @Param("expected") long expected);

  /**
   * @param id 角色ID
   * @return 是否存在组织授予
   */
  @Select("SELECT EXISTS(SELECT 1 FROM sys_org_role_grant WHERE role_id=#{id})")
  boolean roleReferenced(@Param("id") String id);
}
