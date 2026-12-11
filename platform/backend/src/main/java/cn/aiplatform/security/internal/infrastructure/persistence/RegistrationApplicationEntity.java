package cn.aiplatform.security.internal.infrastructure.persistence;

import cn.aiplatform.security.internal.domain.RegistrationState;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/** RegistrationApplication独立数据库映射；空值更新必须能清除旧值。 */
@Data
@TableName("sys_registration_application")
public class RegistrationApplicationEntity {
  /** 申请ID。 */
  @TableId private String id;

  /** 标准化账号。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String username;

  /** 申请姓名。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String displayName;

  /** 未验证联系邮箱。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String email;

  /** 申请说明。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String description;

  /** 处理状态。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private RegistrationState state;

  /** 仅待审时的唯一键。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String pendingUsername;

  /** 审批创建用户ID。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String userId;

  /** 审核主体。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String reviewedBy;

  /** 审核原因。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String reviewReason;

  /** 审核时间。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private LocalDateTime reviewedAt;

  /** 提交时间。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private LocalDateTime createdAt;

  /** 修改时间。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private LocalDateTime updatedAt;

  /** 并发版本。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private long version;
}
