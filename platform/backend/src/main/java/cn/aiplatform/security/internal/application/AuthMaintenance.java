package cn.aiplatform.security.internal.application;

import cn.aiplatform.security.internal.application.port.AuthMaintenanceStore;
import cn.aiplatform.security.internal.application.port.SessionStorage;
import cn.aiplatform.security.internal.domain.ManagedSessionState;
import cn.aiplatform.shared.error.BusinessException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 过期目录与票据清理、撤销仓库删除重试，不改变撤销的数据库权威性。 */
@Service
public class AuthMaintenance {
  private static final Logger LOG = LoggerFactory.getLogger(AuthMaintenance.class);

  /** 有限批维护端口。 */
  private final AuthMaintenanceStore store;

  /** 当前官方会话仓库。 */
  private final SessionStorage storage;

  /** 注册拒绝复用原有事务与审计。 */
  private final RegistrationService registrations;

  /** 当前仓库选择。 */
  private final SecuritySettings settings;

  public AuthMaintenance(
      AuthMaintenanceStore store,
      SessionStorage storage,
      RegistrationService registrations,
      SecuritySettings settings) {
    this.store = store;
    this.storage = storage;
    this.registrations = registrations;
    this.settings = settings;
  }

  /** 有限批次执行；单条失败保留数据库撤销标记供下一轮重试。 */
  public void runBatch() {
    var now = LocalDateTime.now(ZoneOffset.UTC);
    int removed = 0;
    for (var item : store.sessionCandidates(settings.getSession().getStore(), now)) {
      try {
        if (item.state() == ManagedSessionState.ACTIVE && !store.expireIfDue(item.id(), now))
          continue;
        storage.delete(item.repositorySessionId());
        store.repositoryDeleted(item.id());
        removed++;
      } catch (RuntimeException ex) {
        LOG.warn(
            "认证会话清理待重试 managementId={} exceptionType={}", item.id(), ex.getClass().getSimpleName());
      }
    }
    for (var application : store.abandonedApplications(now.minusDays(180))) {
      try {
        registrations.reject(application.id(), application.version(), "申请超过180天未处理，自动结束");
      } catch (BusinessException ex) {
        LOG.info("过期申请已被并发处理 applicationId={}", application.id());
      }
    }
    int purged = store.purge(now);
    if (removed > 0 || purged > 0)
      LOG.info("认证维护完成 repositoryDeletes={} retentionDeletes={}", removed, purged);
  }
}
