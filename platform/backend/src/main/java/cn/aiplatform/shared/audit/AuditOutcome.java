package cn.aiplatform.shared.audit;

/** 全平台统一审计结果，与具体业务状态分离。 */
public enum AuditOutcome {
  /** 操作已完成，变更类记录须随业务提交。 */
  SUCCESS,
  /** 输入、权限或业务前置条件拒绝。 */
  REJECTED,
  /** 未恢复的系统故障。 */
  FAILED
}
