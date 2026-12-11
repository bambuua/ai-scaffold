package cn.aiplatform.security.internal.infrastructure;

import cn.aiplatform.security.internal.application.port.SessionStorage;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

/** 就绪探针核验当前唯一会话仓库，DB模式不会为探针连接Redis。 */
@Component("sessionStorage")
public class SessionStorageHealthIndicator implements HealthIndicator {
  /** 当前选中的官方仓库适配。 */
  private final SessionStorage storage;

  public SessionStorageHealthIndicator(SessionStorage storage) {
    this.storage = storage;
  }

  @Override
  public Health health() {
    try {
      // 固定不存在的探针ID只验证可读取性，禁止检索真实用户会话或返回其详情。
      storage.exists("00000000-0000-0000-0000-000000000000");
      return Health.up().build();
    } catch (RuntimeException ex) {
      return Health.down().build();
    }
  }
}
