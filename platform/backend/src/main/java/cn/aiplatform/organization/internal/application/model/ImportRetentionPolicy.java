package cn.aiplatform.organization.internal.application.model;

import java.time.Duration;

/** 临时导入任务保留策略，不影响永久组织和审计记录。 */
public record ImportRetentionPolicy(
    /** 未提交任务到期后继续保留的时间，默认24小时。 */
    Duration expiredRetention,
    /** 已提交任务摘要及幂等确认的保留时间，默认7天。 */
    Duration committedRetention,
    /** 每次最多清理的任务数。 */
    int batchSize) {}
