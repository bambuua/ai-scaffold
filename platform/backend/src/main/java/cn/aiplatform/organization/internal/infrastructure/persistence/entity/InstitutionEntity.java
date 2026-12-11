package cn.aiplatform.organization.internal.infrastructure.persistence.entity;

import cn.aiplatform.organization.internal.domain.model.OrganizationStatus;
import cn.aiplatform.shared.persistence.AuditedEntity;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 独立机构表映射；只继承技术审计，不合并业务模型。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_institution")
public class InstitutionEntity extends AuditedEntity {
  /** 规范化为大写的全局唯一编码，不可修改或复用。 */
  private String code;

  /** 当前名称，同级规范化名称唯一。 */
  private String name;

  /** 规范化小写名称，用于数据库同级唯一约束。 */
  private String nameKey;

  /** 同类型直接上级ID，可空表示根节点。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String parentId;

  /** 非空父作用域键，根节点使用受控技术哨兵值。 */
  private String parentKey;

  /** 组织类型字典编码，由业务用例验证其有效性。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String typeCode;

  /** 负责人用户标识，可空，用户能力未接入不得设置。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String managerUserId;

  /** 业务说明，可空，最多500字符。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String description;

  /** 同级排序值，较小值排前，同值以名称和ID兜底。 */
  private Integer sortOrder;

  /** 启用或停用状态，序列化取固定状态枚举名称。 */
  private OrganizationStatus status;

  /** 机构简称，可空。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String shortName;

  /** 机构联系人，可空，审计脱敏。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String contactName;

  /** 机构联系电话，可空，审计不得复制明文。 */
  @TableField(updateStrategy = FieldStrategy.ALWAYS)
  private String contactPhone;
}
