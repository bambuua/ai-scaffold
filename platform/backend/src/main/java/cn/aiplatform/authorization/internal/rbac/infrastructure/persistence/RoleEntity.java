package cn.aiplatform.authorization.internal.rbac.infrastructure.persistence;

import cn.aiplatform.authorization.internal.rbac.domain.RoleKind;
import cn.aiplatform.authorization.internal.rbac.domain.RoleStatus;
import cn.aiplatform.shared.persistence.AuditedEntity;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 仅角色资料持久化，不混入用户实体或菜单字段。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_role")
public class RoleEntity extends AuditedEntity {
  /** 永久唯一编码。 */
  private String code;

  /** 角色名称。 */
  private String name;

  /** 可空管理说明。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String description;

  /** 内置/自定义类型。 */
  private RoleKind kind;

  /** 启停状态。 */
  private RoleStatus status;

  /** 同级顺序。 */
  private Integer sortOrder;

  /** 逻辑删除UTC时间。 */
  private java.time.LocalDateTime deletedAt;

  /** 创建主体。 */
  @TableField(updateStrategy = FieldStrategy.NEVER)
  private String createdBy;

  /** 更新主体。 */
  private String updatedBy;
}
