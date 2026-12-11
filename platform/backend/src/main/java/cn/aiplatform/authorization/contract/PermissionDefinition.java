package cn.aiplatform.authorization.contract;

import java.util.List;

/** 只读发行权限定义，数据库和客户端不能改接口映射。 */
public record PermissionDefinition(
    /** 永久动作编码。 */
    String code,
    /** 中文名称。 */
    String name,
    /** 所属模块。 */
    String module,
    /** 资源类别。 */
    String resourceType,
    /** 资源动作。 */
    String action,
    /** SCOPED或PLATFORM。 */
    DataMode dataMode,
    /** NORMAL或HIGH。 */
    Risk risk,
    /** 所依赖读取点。 */
    List<String> requires) {
  /** 数据边界，SCOPED必须交由资源范围权威决定。 */
  public enum DataMode {
    PLATFORM,
    SCOPED
  }

  /** 风险级别，高风险写入默认要求近期认证，明确豁免的角色操作仍按接口授权。 */
  public enum Risk {
    NORMAL,
    HIGH
  }
}
