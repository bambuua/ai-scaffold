package cn.aiplatform.security.internal.infrastructure.persistence;

import cn.aiplatform.security.internal.application.port.SessionDirectoryStore;
import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.security.internal.domain.ManagedSession;
import cn.aiplatform.security.internal.domain.SessionStoreType;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.web.PageResult;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;

/** SessionDirectory存储适配，只在基础设施使用Mapper/SQL。 */
@Repository
public class MybatisSessionDirectoryStore implements SessionDirectoryStore {
  /** 当前聚合Mapper。 */
  private final ManagedSessionMapper mapper;

  public MybatisSessionDirectoryStore(ManagedSessionMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public ManagedSession find(String id) {
    return domain(mapper.selectById(id));
  }

  @Override
  public ManagedSession byRepositoryId(String id) {
    return domain(
        mapper.selectOne(new QueryWrapper<ManagedSessionEntity>().eq("repository_session_id", id)));
  }

  @Override
  public ManagedSession lock(String id) {
    return domain(
        mapper.selectOne(new QueryWrapper<ManagedSessionEntity>().eq("id", id).last("FOR UPDATE")));
  }

  @Override
  public void insert(ManagedSession value) {
    mapper.insert(entity(value));
  }

  @Override
  public void touch(String id, LocalDateTime now, LocalDateTime expiry) {
    mapper.update(
        new UpdateWrapper<ManagedSessionEntity>()
            .eq("id", id)
            .eq("state", "ACTIVE")
            .le("last_access_at", now)
            .set("last_access_at", now)
            .set("idle_expires_at", expiry));
  }

  @Override
  public void save(ManagedSession value, long expected) {
    if (mapper.update(
            entity(value),
            new QueryWrapper<ManagedSessionEntity>().eq("id", value.id()).eq("version", expected))
        != 1) throw new BusinessException(AuthError.AUTH_VERSION_CONFLICT, "会话状态已变化，请刷新");
  }

  @Override
  public List<ManagedSession> active(String accountId) {
    return mapper
        .selectList(
            new QueryWrapper<ManagedSessionEntity>()
                .eq("auth_account_id", accountId)
                .eq("state", "ACTIVE"))
        .stream()
        .map(this::domain)
        .toList();
  }

  @Override
  public PageResult<Map<String, Object>> page(
      boolean grouped,
      String accountId,
      String keyword,
      String kind,
      String method,
      String ip,
      SessionStoreType store,
      int pageNum,
      int pageSize) {
    var q = new QueryWrapper<ManagedSessionEntity>();
    q.eq("state", "ACTIVE")
        .eq("store_backend", store)
        .gt("idle_expires_at", LocalDateTime.now(ZoneOffset.UTC))
        .gt("absolute_expires_at", LocalDateTime.now(ZoneOffset.UTC))
        .apply(
            "auth_epoch=(SELECT a.auth_epoch FROM sys_auth_account a WHERE a.id=auth_account_id)");
    if (accountId != null) q.eq("auth_account_id", accountId);
    if (keyword != null && !keyword.isBlank())
      q.and(w -> w.like("username_snapshot", keyword).or().like("display_name_snapshot", keyword));
    if (kind != null) q.eq("subject_kind", kind);
    if (method != null) q.eq("login_method", method);
    if (ip != null) q.eq("login_ip", ip);
    if (grouped)
      q.select(
              "auth_account_id AS authAccountId",
              "subject_kind AS subjectKind",
              "MAX(username_snapshot) AS username",
              "MAX(display_name_snapshot) AS displayName",
              "COUNT(*) AS sessionCount",
              "MAX(last_access_at) AS lastAccessAt",
              "(SELECT a.version FROM sys_auth_account a WHERE a.id=auth_account_id) AS version")
          .groupBy("auth_account_id", "subject_kind")
          .orderByDesc("MAX(last_access_at)")
          .orderByAsc("auth_account_id");
    else
      q.select(
              "id",
              "auth_account_id AS authAccountId",
              "subject_kind AS subjectKind",
              "username_snapshot AS username",
              "display_name_snapshot AS displayName",
              "login_method AS loginMethod",
              "login_ip AS loginIp",
              "user_agent AS userAgent",
              "authenticated_at AS authenticatedAt",
              "last_access_at AS lastAccessAt",
              "idle_expires_at AS idleExpiresAt",
              "absolute_expires_at AS absoluteExpiresAt",
              "version")
          .orderByDesc("last_access_at")
          .orderByAsc("id");
    var p = mapper.selectMapsPage(new Page<Map<String, Object>>(pageNum, pageSize), q);
    return new PageResult<>(p.getRecords(), p.getTotal(), pageNum, pageSize);
  }

  private ManagedSession domain(ManagedSessionEntity e) {
    if (e == null) return null;
    return new ManagedSession(
        e.getId(),
        e.getAuthAccountId(),
        e.getRepositorySessionId(),
        e.getStoreBackend(),
        e.getSubjectKind(),
        e.getUsernameSnapshot(),
        e.getDisplayNameSnapshot(),
        e.getLoginMethod(),
        e.getLoginIp(),
        e.getUserAgent(),
        e.getAuthenticatedAt(),
        e.getLastAccessAt(),
        e.getIdleExpiresAt(),
        e.getAbsoluteExpiresAt(),
        e.getAuthEpoch(),
        e.getUserAccessVersion(),
        e.getState(),
        e.getEndReason(),
        e.getEndedAt(),
        e.getVersion());
  }

  private ManagedSessionEntity entity(ManagedSession value) {
    var e = new ManagedSessionEntity();
    e.setId(value.id());
    e.setAuthAccountId(value.authAccountId());
    e.setRepositorySessionId(value.repositorySessionId());
    e.setStoreBackend(value.storeBackend());
    e.setSubjectKind(value.subjectKind());
    e.setUsernameSnapshot(value.usernameSnapshot());
    e.setDisplayNameSnapshot(value.displayNameSnapshot());
    e.setLoginMethod(value.loginMethod());
    e.setLoginIp(value.loginIp());
    e.setUserAgent(value.userAgent());
    e.setAuthenticatedAt(value.authenticatedAt());
    e.setLastAccessAt(value.lastAccessAt());
    e.setIdleExpiresAt(value.idleExpiresAt());
    e.setAbsoluteExpiresAt(value.absoluteExpiresAt());
    e.setAuthEpoch(value.authEpoch());
    e.setUserAccessVersion(value.userAccessVersion());
    e.setState(value.state());
    e.setEndReason(value.endReason());
    e.setEndedAt(value.endedAt());
    e.setVersion(value.version());
    return e;
  }
}
