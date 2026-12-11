package cn.aiplatform.shared.persistence;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;
import lombok.Data;

/** 持久化技术审计字段；业务字段必须在各独立实体中定义。 */
@Data
public abstract class AuditedEntity {
  /** 服务端分配的稳定UUID主键。 */
  @TableId(type = IdType.INPUT)
  private String id;

  /** 并发版本，由条件更新检查，不能由客户端任意覆盖。 */
  private Long version;

  /** 数据库生成的UTC创建时间，禁止业务更新。 */
  @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
  private LocalDateTime createdAt;

  /** 数据库维护的UTC更新时间，禁止客户端修改。 */
  @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
  private LocalDateTime updatedAt;
}
