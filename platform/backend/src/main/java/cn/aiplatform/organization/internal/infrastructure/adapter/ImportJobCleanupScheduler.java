package cn.aiplatform.organization.internal.infrastructure.adapter;

import cn.aiplatform.organization.internal.application.command.ImportJobCleanup;
import cn.aiplatform.shared.observability.ExceptionDiagnostics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 定时入口驱动有界清理；失败留诊断，由下一周期再执行，不无限立即重试。 */
@Component
public class ImportJobCleanupScheduler {
  private static final Logger LOG = LoggerFactory.getLogger(ImportJobCleanupScheduler.class);

  /** 原子清理用例，不直接操作业务表。 */
  private final ImportJobCleanup cleanup;

  public ImportJobCleanupScheduler(ImportJobCleanup cleanup) {
    this.cleanup = cleanup;
  }

  /** 按小时执行一批清理，延迟可通过标准Duration配置调整。 */
  @Scheduled(
      initialDelayString = "${platform.organization.imports.cleanup-delay:PT1H}",
      fixedDelayString = "${platform.organization.imports.cleanup-delay:PT1H}")
  public void run() {
    try {
      int count = cleanup.clean();
      if (count > 0) LOG.info("临时导入任务清理已提交 count={}", count);
    } catch (RuntimeException failure) {
      LOG.error("临时导入任务清理失败 stack={}", ExceptionDiagnostics.stackTrace(failure));
    }
  }
}
