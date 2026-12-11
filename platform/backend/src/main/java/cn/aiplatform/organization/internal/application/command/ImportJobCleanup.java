package cn.aiplatform.organization.internal.application.command;

import cn.aiplatform.organization.internal.application.model.ImportRetentionPolicy;
import cn.aiplatform.organization.internal.application.port.ImportJobStore;
import java.time.Clock;
import org.springframework.stereotype.Service;

/** 按策略清理临时任务，持久化适配器保证每批原子提交。 */
@Service
public class ImportJobCleanup {
  /** 临时任务存储，清理不得触及组织、编码墓碑或永久审计。 */
  private final ImportJobStore jobs;

  /** 可配置保留时间和单次容量。 */
  private final ImportRetentionPolicy policy;

  /** 统一UTC时钟，使时间边界可替换验证。 */
  private final Clock clock;

  public ImportJobCleanup(ImportJobStore jobs, ImportRetentionPolicy policy, Clock clock) {
    this.jobs = jobs;
    this.policy = policy;
    this.clock = clock;
  }

  /**
   * 执行一批清理；调用结束说明该批存储事务已提交。
   *
   * @return 实际清理任务数，未达到边界返回0
   */
  public int clean() {
    var now = clock.instant();
    return jobs.purge(
        now.minus(policy.expiredRetention()),
        now.minus(policy.committedRetention()),
        policy.batchSize());
  }
}
