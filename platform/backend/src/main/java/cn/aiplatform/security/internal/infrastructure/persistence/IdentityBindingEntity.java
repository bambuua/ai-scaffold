package cn.aiplatform.security.internal.infrastructure.persistence;

import cn.aiplatform.security.internal.domain.BindingState;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/** IdentityBinding独立数据库映射；空值更新必须能清除旧值。 */
@Data
@TableName("sys_external_identity_binding")
public class IdentityBindingEntity {
  /** 绑定ID。 */
  @TableId private String id;

  /** 认证主体。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String authAccountId;

  /** 配置提供方。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String providerKey;

  /** 可信发行者。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String issuer;

  /** 区分大小写的外部主体。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String subject;

  /** 绑定状态。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private BindingState state;

  /** 操作原因。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String reason;

  /** 首次操作者。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String createdBy;

  /** 撤销操作者。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String revokedBy;

  /** 绑定时间。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private LocalDateTime createdAt;

  /** 当前撤销时间。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private LocalDateTime revokedAt;

  /** 并发版本。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private long version;
}
