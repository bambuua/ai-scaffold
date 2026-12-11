package cn.aiplatform.user.internal.infrastructure;

import cn.aiplatform.shared.persistence.AuditedEntity;
import cn.aiplatform.user.internal.domain.UserStatus;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 独立用户持久化实体，不包含密码和授权关系。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user")
public class UserEntity extends AuditedEntity {
  /** 不可变规范化账号。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String username;

  /** 显示姓名。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String displayName;

  /** 唯一所属机构。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String institutionId;

  /** 可空部门，空表示机构直属。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String departmentId;

  /** 非唯一展示工号。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String employeeNo;

  /** 非登录邮箱。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String email;

  /** 联系号码。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String phone;

  /** 纯文本说明。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String description;

  /** 业务生命周期。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private UserStatus status;

  /** 当前状态变更原因。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String statusReason;

  /** 创建操作者。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String createdBy;

  /** 最近操作者。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String updatedBy;

  /** 注销UTC时间。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private LocalDateTime closedAt;

  /** 访问版本，仅组织和业务状态改变时递增。 */
  private Long accessVersion;
}
