package cn.aiplatform.shared.audit;

import java.time.Instant;

/** 全平台统一的只读审计记录，不提供业务模块修改或删除入口。 */
public record AuditLogEntry(
    /** 审计ID。 */
    String id,
    /** 稳定所属模块。 */
    String module,
    /** 从可信上下文取得的操作者。 */
    String actor,
    /** 稳定动作标识。 */
    String action,
    /** 可空目标对象ID。 */
    String objectId,
    /** 可空对象类型。 */
    String objectType,
    /** SUCCESS、REJECTED或FAILED。 */
    String result,
    /** 公共规则脱敏后的JSON摘要。 */
    String detail,
    /** 可空请求关联标识。 */
    String traceId,
    /** UTC发生时间。 */
    Instant occurredAt) {}
