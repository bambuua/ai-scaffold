package cn.aiplatform.organization.internal.application.port;

import java.time.Instant;
import java.util.Set;

/** 导入任务存储端口；预检与提交的修订号必须相同。 */
public interface ImportJobStore {
  record Job(
      String id,
      String actor,
      String status,
      String payload,
      String errors,
      long revision,
      String previewToken,
      Instant expiresAt,
      /** 原候选行数，提交清除原文后仍用于结果查询与重复确认。 */
      int rowCount,
      /** 原上传文件SHA-256摘要；历史任务可空，不存储原文件。 */
      String fileSha256) {}

  /**
   * 保存预检任务快照，不写机构或部门；payload仅供原创建者确认使用。
   *
   * @param job 包含归属、修订号和有效期的导入任务快照。
   */
  void save(Job job);

  /**
   * 按稳定标识读取持久化对象；不存在返回空，由应用用例决定业务错误。
   *
   * @return 存储快照；不存在时为空，由用例决定业务错误。
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   */
  Job find(String id);

  /**
   * 只允许READY任务转为COMMITTED；条件更新失败表示状态冲突。
   *
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   */
  void committed(String id);

  /**
   * 一次读取包含墓碑的已用编码集合，支持批量预检而不逐行查询。
   *
   * @return 包含历史墓碑的已用编码集合。
   */
  Set<String> usedCodes();

  /**
   * 有界清理过期预检及超过保留期的已提交任务，不删除业务或审计。
   *
   * @param expiredBefore 未提交任务的到期时间清理边界
   * @param committedBefore 已提交任务的完成时间清理边界
   * @param batchSize 单次最大删除数，必须为正数
   * @return 实际清理的任务数量
   */
  int purge(Instant expiredBefore, Instant committedBefore, int batchSize);
}
