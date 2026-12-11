package cn.aiplatform.security.internal.domain;

import java.time.LocalDateTime;
import lombok.Builder;

/** IdentityBinding业务快照，与持久化实体分离；秘密字段只在受控服务内部使用。 */
@Builder(toBuilder = true)
public record IdentityBinding(
    /** 绑定ID。 */
    String id,
    /** 认证主体。 */
    String authAccountId,
    /** 配置提供方。 */
    String providerKey,
    /** 可信发行者。 */
    String issuer,
    /** 区分大小写的外部主体。 */
    String subject,
    /** 绑定状态。 */
    BindingState state,
    /** 操作原因。 */
    String reason,
    /** 首次操作者。 */
    String createdBy,
    /** 撤销操作者。 */
    String revokedBy,
    /** 绑定时间。 */
    LocalDateTime createdAt,
    /** 当前撤销时间。 */
    LocalDateTime revokedAt,
    /** 并发版本。 */
    long version) {}
