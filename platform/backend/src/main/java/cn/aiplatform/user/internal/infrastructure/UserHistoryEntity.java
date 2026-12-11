package cn.aiplatform.user.internal.infrastructure;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;

/** 用户归属历史，区别于公共操作审计。 */
@Data
@TableName("sys_user_org_history")
public class UserHistoryEntity {
  /** 历史ID。 */
  @TableId private String id;

  /** 用户ID。 */
  private String userId;

  /** 原机构，可空表示初始归属。 */
  private String fromInstitutionId;

  /** 原部门。 */
  private String fromDepartmentId;

  /** 目标机构。 */
  private String toInstitutionId;

  /** 目标部门。 */
  private String toDepartmentId;

  /** 变更原因。 */
  private String reason;

  /** 操作主体。 */
  private String operatorId;

  /** UTC操作时间。 */
  private LocalDateTime changedAt;
}
