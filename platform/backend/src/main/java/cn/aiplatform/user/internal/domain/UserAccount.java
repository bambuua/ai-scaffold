package cn.aiplatform.user.internal.domain;

import java.time.LocalDateTime;

/** 用户账号快照；业务操作生成新快照，不向应用泄露MyBatis实体。 */
public record UserAccount(
    /** 稳定用户ID。 */
    String id,
    /** 不可变规范化账号。 */
    String username,
    /** 显示姓名。 */
    String displayName,
    /** 唯一所属机构。 */
    String institutionId,
    /** 可空部门，空表示机构直属。 */
    String departmentId,
    /** 非唯一展示工号。 */
    String employeeNo,
    /** 非登录邮箱。 */
    String email,
    /** 联系号码。 */
    String phone,
    /** 纯文本说明。 */
    String description,
    /** 业务生命周期。 */
    UserStatus status,
    /** 当前状态变更原因。 */
    String statusReason,
    /** 创建操作者。 */
    String createdBy,
    /** 最近操作者。 */
    String updatedBy,
    /** 注销UTC时间。 */
    LocalDateTime closedAt,
    /** 并发版本。 */
    Long version,
    /** UTC创建时间。 */
    LocalDateTime createdAt,
    /** UTC更新时间。 */
    LocalDateTime updatedAt,
    /** 组织/状态访问版本，资料编辑不递增。 */
    long accessVersion) {}
