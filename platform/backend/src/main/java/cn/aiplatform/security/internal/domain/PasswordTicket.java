package cn.aiplatform.security.internal.domain;

import java.time.LocalDateTime;
import lombok.Builder;

/** PasswordTicket业务快照，与持久化实体分离；秘密字段只在受控服务内部使用。 */
@Builder(toBuilder = true)
public record PasswordTicket(
    /** 管理ID。 */
    String id,
    /** 目标认证主体。 */
    String authAccountId,
    /** 用途。 */
    TicketPurpose purpose,
    /** 高熵票据SHA256摘要，不回显。 */
    byte[] tokenHash,
    /** 消费状态。 */
    TicketState state,
    /** 签发访问版本。 */
    long authEpoch,
    /** 过期时间。 */
    LocalDateTime expiresAt,
    /** 消费时间。 */
    LocalDateTime consumedAt,
    /** 签发主体。 */
    String issuedBy,
    /** 签发原因。 */
    String reason,
    /** 并发版本。 */
    long version) {}
