package cn.aiplatform.shared.audit;

import java.util.Map;

/** 业务只声明事件语义及允许记录的数据；公共审计补充身份、时间和关联标识。 */
public record AuditEvent(
    /** 稳定业务模块标识，如organization。 */
    String module,
    /** 稳定操作标识，不使用展示文案分支。 */
    String action,
    /** 被操作对象类型；通用请求可空。 */
    String objectType,
    /** 被操作对象ID，尚不能定位对象时可空。 */
    String objectId,
    /** 全平台统一结果。 */
    AuditOutcome outcome,
    /** 白名单摘要或前后值；禁止提交原文件、密码、令牌等无关内容。 */
    Map<String, Object> detail) {
  /** 校验公共字段边界；业务规则仍归各模块。 */
  public AuditEvent {
    if (module == null
        || !module.matches("[a-z][a-z0-9_.-]{1,63}")
        || action == null
        || action.isBlank()
        || action.length() > 64
        || outcome == null
        || (objectType != null && objectType.length() > 64)
        || (objectId != null && objectId.length() > 128))
      throw new IllegalArgumentException("审计事件标识无效");
    detail =
        detail == null
            ? Map.of()
            : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(detail));
  }

  /**
   * 声明已完成的业务事件，公共服务负责事务、脱敏和保存。
   *
   * @param module 业务模块标识
   * @param action 稳定动作
   * @param objectType 对象类型，可空
   * @param objectId 对象ID，可空
   * @param detail 允许记录的摘要或前后值
   * @return 未补充环境信息的审计事件
   */
  public static AuditEvent success(
      String module,
      String action,
      String objectType,
      String objectId,
      Map<String, Object> detail) {
    return new AuditEvent(module, action, objectType, objectId, AuditOutcome.SUCCESS, detail);
  }
}
