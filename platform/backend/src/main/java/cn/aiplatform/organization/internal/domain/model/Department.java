package cn.aiplatform.organization.internal.domain.model;

/** 部门权威状态；不与另一业务对象共享实体。 */
public record Department(
    /** 稳定对象标识，移动和改名均不改变。 */
    String id,
    /** 唯一所属机构，创建后不可修改。 */
    String institutionId,
    /** 同类型的直接父节点，空表示当前树的根。 */
    String parentId,
    /** 本对象独立业务字段。 */
    DepartmentFields fields,
    /** 当前启用或停用状态，不表示外部资源状态。 */
    OrganizationStatus status,
    /** 乐观锁版本，每次成功变更递增。 */
    long version,
    /** UTC创建时间，只读。 */
    String createdAt,
    /** UTC最后修改时间，只读。 */
    String updatedAt) {}
