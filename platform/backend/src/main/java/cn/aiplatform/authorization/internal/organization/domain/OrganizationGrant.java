package cn.aiplatform.authorization.internal.organization.domain;

import java.time.LocalDateTime;

/** 显式组织角色授予，不复制组织成员。 */
public record OrganizationGrant(
    /** 授予记录ID。 */
    String id,
    /** 机构或部门。 */
    OrgType orgType,
    /** 组织锚点。 */
    String orgId,
    /** 自定义角色。 */
    String roleId,
    /** 角色名称。 */
    String roleName,
    /** 是否包含下级。 */
    Coverage coverage,
    /** 是否启用。 */
    Status status,
    /** 乐观版本。 */
    long version,
    /** 更新时间。 */
    LocalDateTime updatedAt,
    /** 最后维护者。 */
    String updatedBy) {
  public enum OrgType {
    INSTITUTION,
    DEPARTMENT
  }

  public enum Coverage {
    DIRECT,
    SUBTREE
  }

  public enum Status {
    ENABLED,
    DISABLED
  }
}
