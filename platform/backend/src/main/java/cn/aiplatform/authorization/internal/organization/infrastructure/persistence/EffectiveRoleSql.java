package cn.aiplatform.authorization.internal.organization.infrastructure.persistence;

/** 有效角色来源公共查询。只沿当前用户的祖先链查找，不展开所有组织成员。 */
public final class EffectiveRoleSql {
  private EffectiveRoleSql() {}

  /** 直接来源保持原规则；组织来源校验完整归属路径及角色安全边界。 */
  public static final String SOURCES =
      """
      WITH RECURSIVE
      member AS (
        SELECT id,institution_id,department_id FROM sys_user
        WHERE id=#{userId} AND status='ACTIVE'
      ),
      institutions AS (
        SELECT n.id,n.parent_id,n.status,0 AS depth FROM sys_institution n JOIN member m ON m.institution_id=n.id
        UNION ALL
        SELECT n.id,n.parent_id,n.status,p.depth+1 FROM sys_institution n JOIN institutions p ON p.parent_id=n.id WHERE p.depth<128
      ),
      departments AS (
        SELECT n.id,n.parent_id,n.status,0 AS depth FROM sys_department n
        JOIN member m ON m.department_id=n.id AND m.institution_id=n.institution_id
        UNION ALL
        SELECT n.id,n.parent_id,n.status,p.depth+1 FROM sys_department n JOIN departments p ON p.parent_id=n.id WHERE p.depth<128
      ),
      anchors AS (
        SELECT 'INSTITUTION' AS org_type,id,depth FROM institutions
        UNION ALL SELECT 'DEPARTMENT',id,depth FROM departments
      ),
      effective_sources AS (
        SELECT user_id,role_id,'DIRECT' AS source_type,CAST(NULL AS CHAR(36)) AS org_id,
               CAST(NULL AS CHAR(24)) AS coverage
          FROM sys_user_role WHERE user_id=#{userId}
        UNION ALL
        SELECT m.id,g.role_id,g.org_type,g.org_id,g.coverage
          FROM member m JOIN anchors a
          JOIN sys_org_role_grant g ON g.org_id=a.id AND g.org_type=a.org_type
          JOIN sys_role r ON r.id=g.role_id AND r.kind='CUSTOM' AND r.status='ENABLED' AND r.deleted_at IS NULL
          WHERE g.status='ENABLED' AND (a.depth=0 OR g.coverage='SUBTREE')
          AND EXISTS(SELECT 1 FROM institutions WHERE parent_id IS NULL)
          AND NOT EXISTS(SELECT 1 FROM institutions WHERE status<>'ACTIVE')
          AND (m.department_id IS NULL OR (EXISTS(SELECT 1 FROM departments WHERE parent_id IS NULL)
            AND NOT EXISTS(SELECT 1 FROM departments WHERE status<>'ACTIVE')))
      ),
      effective_roles AS (SELECT DISTINCT user_id,role_id FROM effective_sources)
      """;
}
