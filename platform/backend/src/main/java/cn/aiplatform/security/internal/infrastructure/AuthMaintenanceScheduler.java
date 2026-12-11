package cn.aiplatform.security.internal.infrastructure;

import cn.aiplatform.security.internal.application.AuthMaintenance;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 调度与业务维护分离，失败输出运行日志且下轮继续。 */
@Component
public class AuthMaintenanceScheduler {
  /** 认证维护用例。 */
  private final AuthMaintenance maintenance;

  public AuthMaintenanceScheduler(AuthMaintenance maintenance) {
    this.maintenance = maintenance;
  }

  /** 每分钟重试撤销仓库删除并清理过期数据，首次延迟避免启动期间争用。 */
  @Scheduled(
      fixedDelayString = "${platform.security.maintenance-delay-ms:60000}",
      initialDelayString = "${platform.security.maintenance-initial-delay-ms:60000}")
  public void execute() {
    try {
      maintenance.runBatch();
    } catch (RuntimeException ex) {
      LoggerFactory.getLogger(AuthMaintenanceScheduler.class)
          .warn("认证维护批次失败 exceptionType={}", ex.getClass().getSimpleName());
    }
  }
}
