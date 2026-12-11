package cn.aiplatform.organization.internal.application.model;

import java.util.List;

/** 只有无错误、未过期的预检任务才能提交，任务只对创建者开放。 */
public record ImportPreview(
    /** 预检任务ID，查询和提交须校验创建者。 */
    String id,
    /** READY、INVALID或COMMITTED任务状态。 */
    String status,
    /** 工作簿候选数据总行数，不包含表头。 */
    int rowCount,
    /** 逐行预检错误；非空任务不可提交。 */
    List<ImportError> errors,
    /** 仅供创建者确认当前预检的令牌，不能替代身份授权。 */
    String previewToken,
    /** 预检到期的UTC时间，过期须重新预检。 */
    String expiresAt) {}
