package cn.aiplatform.security.internal.infrastructure.persistence;

import cn.aiplatform.security.internal.domain.TicketPurpose;
import cn.aiplatform.security.internal.domain.TicketState;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/** PasswordTicket独立数据库映射；空值更新必须能清除旧值。 */
@Data
@TableName("sys_auth_ticket")
public class PasswordTicketEntity {
  /** 管理ID。 */
  @TableId private String id;

  /** 目标认证主体。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String authAccountId;

  /** 用途。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private TicketPurpose purpose;

  /** 高熵票据SHA256摘要，不回显。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  @lombok.ToString.Exclude
  private byte[] tokenHash;

  /** 消费状态。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private TicketState state;

  /** 签发访问版本。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private long authEpoch;

  /** 过期时间。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private LocalDateTime expiresAt;

  /** 消费时间。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private LocalDateTime consumedAt;

  /** 签发主体。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String issuedBy;

  /** 签发原因。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String reason;

  /** 并发版本。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private long version;
}
