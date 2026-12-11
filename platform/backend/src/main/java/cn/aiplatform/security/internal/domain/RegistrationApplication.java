package cn.aiplatform.security.internal.domain;

import java.time.LocalDateTime;
import lombok.Builder;

/** RegistrationApplication业务快照，与持久化实体分离；秘密字段只在受控服务内部使用。 */
@Builder(toBuilder = true)
public record RegistrationApplication(
    /** 申请ID。 */
    String id,
    /** 标准化账号。 */
    String username,
    /** 申请姓名。 */
    String displayName,
    /** 未验证联系邮箱。 */
    String email,
    /** 申请说明。 */
    String description,
    /** 处理状态。 */
    RegistrationState state,
    /** 仅待审时的唯一键。 */
    String pendingUsername,
    /** 审批创建用户ID。 */
    String userId,
    /** 审核主体。 */
    String reviewedBy,
    /** 审核原因。 */
    String reviewReason,
    /** 审核时间。 */
    LocalDateTime reviewedAt,
    /** 提交时间。 */
    LocalDateTime createdAt,
    /** 修改时间。 */
    LocalDateTime updatedAt,
    /** 并发版本。 */
    long version) {}
