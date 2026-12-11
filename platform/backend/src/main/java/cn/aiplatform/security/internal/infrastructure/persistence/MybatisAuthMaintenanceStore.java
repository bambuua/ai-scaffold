package cn.aiplatform.security.internal.infrastructure.persistence;

import cn.aiplatform.security.internal.application.port.AuthMaintenanceStore;
import cn.aiplatform.security.internal.application.port.RegistrationStore;
import cn.aiplatform.security.internal.application.port.SessionDirectoryStore;
import cn.aiplatform.security.internal.domain.ManagedSession;
import cn.aiplatform.security.internal.domain.RegistrationApplication;
import cn.aiplatform.security.internal.domain.SessionStoreType;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Repository;

/** 有限批次维护SQL集中在基础设施；跨模块身份有效性仍由应用公开契约核验。 */
@Repository
public class MybatisAuthMaintenanceStore implements AuthMaintenanceStore {
  /** 目录候选映射。 */
  private final ManagedSessionMapper sessions;

  /** 过期申请映射。 */
  private final RegistrationApplicationMapper applications;

  /** 票据保留期映射。 */
  private final PasswordTicketMapper tickets;

  /** 目录领域转换端口。 */
  private final SessionDirectoryStore directory;

  /** 注册领域转换端口。 */
  private final RegistrationStore registrations;

  public MybatisAuthMaintenanceStore(
      ManagedSessionMapper sessions,
      RegistrationApplicationMapper applications,
      PasswordTicketMapper tickets,
      SessionDirectoryStore directory,
      RegistrationStore registrations) {
    this.sessions = sessions;
    this.applications = applications;
    this.tickets = tickets;
    this.directory = directory;
    this.registrations = registrations;
  }

  @Override
  public List<ManagedSession> sessionCandidates(SessionStoreType store, LocalDateTime now) {
    // 最先处理撤销记录；已过期记录在仓库删除成功前保留供下次重试。
    return sessions
        .selectList(
            new QueryWrapper<ManagedSessionEntity>()
                .eq("store_backend", store)
                .eq("repository_deleted", false)
                .and(
                    q ->
                        q.ne("state", "ACTIVE")
                            .or()
                            .le("idle_expires_at", now)
                            .or()
                            .le("absolute_expires_at", now)
                            .or()
                            .apply(
                                "auth_epoch<>(SELECT a.auth_epoch FROM sys_auth_account a WHERE a.id=auth_account_id)"))
                .orderByAsc("last_access_at")
                .last("LIMIT 500"))
        .stream()
        .map(e -> directory.find(e.getId()))
        .toList();
  }

  @Override
  public List<RegistrationApplication> abandonedApplications(LocalDateTime before) {
    return applications
        .selectList(
            new QueryWrapper<RegistrationApplicationEntity>()
                .eq("state", "PENDING")
                .lt("created_at", before)
                .orderByAsc("created_at")
                .last("LIMIT 100"))
        .stream()
        .map(e -> registrations.find(e.getId()))
        .toList();
  }

  @Override
  public int purge(LocalDateTime now) {
    int count =
        tickets.delete(
            new QueryWrapper<PasswordTicketEntity>()
                .lt("expires_at", now.minusDays(30))
                .last("LIMIT 500"));
    return count
        + sessions.delete(
            new QueryWrapper<ManagedSessionEntity>()
                .ne("state", "ACTIVE")
                .lt("ended_at", now.minusDays(7))
                .lt("absolute_expires_at", now.minusDays(7))
                .last("LIMIT 500"));
  }

  @Override
  public void repositoryDeleted(String managementId) {
    sessions.update(
        new UpdateWrapper<ManagedSessionEntity>()
            .eq("id", managementId)
            .ne("state", "ACTIVE")
            .set("repository_deleted", true));
  }

  @Override
  public boolean expireIfDue(String managementId, LocalDateTime now) {
    return sessions.update(
            new UpdateWrapper<ManagedSessionEntity>()
                .eq("id", managementId)
                .eq("state", "ACTIVE")
                .and(
                    q ->
                        q.le("idle_expires_at", now)
                            .or()
                            .le("absolute_expires_at", now)
                            .or()
                            .apply(
                                "auth_epoch<>(SELECT a.auth_epoch FROM sys_auth_account a WHERE a.id=auth_account_id)"))
                .set("state", "ENDED")
                .set("ended_at", now)
                .set("end_reason", "MAINTENANCE_EXPIRED")
                .setSql("version=version+1"))
        == 1;
  }
}
