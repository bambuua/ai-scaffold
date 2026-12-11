package cn.aiplatform.security.internal.infrastructure.persistence;

import cn.aiplatform.security.internal.application.port.AccountStore;
import cn.aiplatform.security.internal.domain.AuthAccount;
import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.security.internal.domain.PasswordState;
import cn.aiplatform.security.internal.domain.SubjectKind;
import cn.aiplatform.shared.error.BusinessException;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Account存储适配，只在基础设施使用Mapper/SQL。 */
@Repository
public class MybatisAccountStore implements AccountStore {
  /** 当前聚合Mapper。 */
  private final AuthAccountMapper mapper;

  public MybatisAccountStore(AuthAccountMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public AuthAccount find(String id) {
    return domain(mapper.selectById(id));
  }

  @Override
  public AuthAccount bySubject(SubjectKind kind, String subjectId) {
    return domain(
        mapper.selectOne(
            new QueryWrapper<AuthAccountEntity>()
                .eq("subject_kind", kind)
                .eq("subject_id", subjectId)));
  }

  @Override
  public AuthAccount ensure(SubjectKind kind, String subjectId, PasswordState state) {
    mapper.insertIfAbsent(UUID.randomUUID().toString(), kind.name(), subjectId, state.name());
    return bySubject(kind, subjectId);
  }

  @Override
  public AuthAccount lock(String id) {
    return domain(
        mapper.selectOne(new QueryWrapper<AuthAccountEntity>().eq("id", id).last("FOR UPDATE")));
  }

  @Override
  public void save(AuthAccount value, long expected) {
    if (mapper.update(
            entity(value),
            new QueryWrapper<AuthAccountEntity>().eq("id", value.id()).eq("version", expected))
        != 1) throw new BusinessException(AuthError.AUTH_VERSION_CONFLICT, "认证状态已变化，请刷新");
  }

  private AuthAccount domain(AuthAccountEntity e) {
    if (e == null) return null;
    return new AuthAccount(
        e.getId(),
        e.getSubjectKind(),
        e.getSubjectId(),
        e.getPasswordHash(),
        e.getPasswordState(),
        e.getAuthEpoch(),
        e.getFailedCount(),
        e.getFailureWindowStarted(),
        e.getLockedUntil(),
        e.getPasswordChangedAt(),
        e.getVersion());
  }

  private AuthAccountEntity entity(AuthAccount value) {
    var e = new AuthAccountEntity();
    e.setId(value.id());
    e.setSubjectKind(value.subjectKind());
    e.setSubjectId(value.subjectId());
    e.setPasswordHash(value.passwordHash());
    e.setPasswordState(value.passwordState());
    e.setAuthEpoch(value.authEpoch());
    e.setFailedCount(value.failedCount());
    e.setFailureWindowStarted(value.failureWindowStarted());
    e.setLockedUntil(value.lockedUntil());
    e.setPasswordChangedAt(value.passwordChangedAt());
    e.setVersion(value.version());
    return e;
  }
}
