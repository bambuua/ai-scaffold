package cn.aiplatform.security.internal.infrastructure.persistence;

import cn.aiplatform.security.internal.domain.PasswordState;
import cn.aiplatform.security.internal.domain.SubjectKind;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/** AuthAccount独立数据库映射；空值更新必须能清除旧值。 */
@Data
@TableName("sys_auth_account")
public class AuthAccountEntity {
  /** 认证ID。 */
  @TableId private String id;

  /** 身份域。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private SubjectKind subjectKind;

  /** 业务用户ID或原引导用户名。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String subjectId;

  /** 仅普通用户编码密码，禁止回显。 */
  @lombok.ToString.Exclude
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String passwordHash;

  /** 本地凭据状态。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private PasswordState passwordState;

  /** 凭据撤销版本。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private long authEpoch;

  /** 失败次数。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private int failedCount;

  /** 失败窗口起点。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private LocalDateTime failureWindowStarted;

  /** 临时锁定截止。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private LocalDateTime lockedUntil;

  /** 最近改密时间。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private LocalDateTime passwordChangedAt;

  /** 管理并发版本。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private long version;
}
