package cn.aiplatform.organization.internal.domain.model;

/** 组织数据传输审计的稳定动作，不代表浏览器已经收到文件。 */
public enum TransferAction {
  /** 预检任务及其校验结果已持久化。 */
  IMPORT_PREVIEWED,
  /** 本次任务已经原子导入，重复确认不新增审计。 */
  IMPORT_COMMITTED,
  /** 导出文件已生成并完成摘要审计。 */
  EXPORT_GENERATED
}
