package cn.aiplatform.security.internal.domain;

import java.time.LocalDateTime;
import lombok.Builder;

/** ManagedSession业务快照，与持久化实体分离；秘密字段只在受控服务内部使用。 */
@Builder(toBuilder = true)
public record ManagedSession(
    /** 非凭据管理ID。 */
    String id,
    /** 认证主体。 */
    String authAccountId,
    /** 真实Session ID，仅后端可见。 */
    String repositorySessionId,
    /** 会话存储。 */
    SessionStoreType storeBackend,
    /** 身份域。 */
    SubjectKind subjectKind,
    /** 登录账号快照。 */
    String usernameSnapshot,
    /** 登录姓名快照。 */
    String displayNameSnapshot,
    /** 登录方式。 */
    String loginMethod,
    /** 可信来源IP。 */
    String loginIp,
    /** 客户端自报信息。 */
    String userAgent,
    /** 认证时间。 */
    LocalDateTime authenticatedAt,
    /** 最近请求时间。 */
    LocalDateTime lastAccessAt,
    /** 空闲到期。 */
    LocalDateTime idleExpiresAt,
    /** 绝对到期。 */
    LocalDateTime absoluteExpiresAt,
    /** 认证撤销版本。 */
    long authEpoch,
    /** 业务访问版本。 */
    long userAccessVersion,
    /** 目录状态。 */
    ManagedSessionState state,
    /** 结束原因码。 */
    String endReason,
    /** 结束时间。 */
    LocalDateTime endedAt,
    /** 状态管理版本。 */
    long version) {}
