package cn.aiplatform.authorization.internal.rbac.domain;

import java.time.LocalDateTime;

/** 角色资料快照，不包含用户凭据或会话状态。 */
public record Role(
    /** 稳定ID。 */
    String id,
    /** 永久唯一小写编码。 */
    String code,
    /** 中文名称。 */
    String name,
    /** 说明，可空。 */
    String description,
    /** 角色类型。 */
    RoleKind kind,
    /** 显式状态。 */
    RoleStatus status,
    /** 同级顺序。 */
    int sortOrder,
    /** 乐观资料版本。 */
    long version,
    /** UTC更新时间。 */
    LocalDateTime updatedAt) {}
