package cn.aiplatform.authorization.internal.menu.infrastructure.persistence;

import cn.aiplatform.authorization.internal.menu.domain.MenuStatus;
import cn.aiplatform.authorization.internal.menu.domain.MenuType;
import cn.aiplatform.shared.persistence.AuditedEntity;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 仅映射菜单持久化，不承载角色和资源规则。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_menu_node")
public class MenuEntity extends AuditedEntity {
  /** 永久唯一编码。 */
  private String code;

  /** 显示名称。 */
  private String name;

  /** 固定节点类型。 */
  private MenuType type;

  /** 直属父节点，可空。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String parentId;

  /** 受控页面键。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String pageKey;

  /** 管理员填写的站内路由。 */
  private String routePath;

  /** 受控按钮动作键。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String actionKey;

  /** 只读发行权限点。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String permissionCode;

  /** 图标白名单键。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String iconKey;

  /** 同级顺序。 */
  private Integer sortOrder;

  /** 启停状态。 */
  private MenuStatus status;

  /** 仅影响展示。 */
  private Boolean hidden;

  /** 管理备注。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String description;

  /** 系统入口保护。 */
  private Boolean protectedNode;

  /** 创建主体。 */
  @TableField(updateStrategy = FieldStrategy.NEVER)
  private String createdBy;

  /** 更新主体。 */
  private String updatedBy;

  /** UTC删除时间，保留永久编码。 */
  private LocalDateTime deletedAt;
}
