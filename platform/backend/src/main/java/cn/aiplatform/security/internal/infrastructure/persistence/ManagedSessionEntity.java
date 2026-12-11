package cn.aiplatform.security.internal.infrastructure.persistence;

import cn.aiplatform.security.internal.domain.ManagedSessionState;
import cn.aiplatform.security.internal.domain.SessionStoreType;
import cn.aiplatform.security.internal.domain.SubjectKind;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/** ManagedSession独立数据库映射；空值更新必须能清除旧值。 */
@Data
@TableName("sys_auth_session")
public class ManagedSessionEntity {
  /** 非凭据管理ID。 */
  @TableId private String id;

  /** 认证主体。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String authAccountId;

  /** 真实Session ID，仅后端可见。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  @lombok.ToString.Exclude
  private String repositorySessionId;

  /** 会话存储。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private SessionStoreType storeBackend;

  /** 身份域。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private SubjectKind subjectKind;

  /** 登录账号快照。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String usernameSnapshot;

  /** 登录姓名快照。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String displayNameSnapshot;

  /** 登录方式。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String loginMethod;

  /** 可信来源IP。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String loginIp;

  /** 客户端自报信息。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String userAgent;

  /** 认证时间。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private LocalDateTime authenticatedAt;

  /** 最近请求时间。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private LocalDateTime lastAccessAt;

  /** 空闲到期。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private LocalDateTime idleExpiresAt;

  /** 绝对到期。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private LocalDateTime absoluteExpiresAt;

  /** 认证撤销版本。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private long authEpoch;

  /** 业务访问版本。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private long userAccessVersion;

  /** 目录状态。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private ManagedSessionState state;

  /** 结束原因码。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String endReason;

  /** 结束时间。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private LocalDateTime endedAt;

  /** 状态管理版本。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private long version;
}
