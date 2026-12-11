package cn.aiplatform.security.internal.infrastructure.persistence;

import cn.aiplatform.security.internal.application.port.BindingStore;
import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.security.internal.domain.IdentityBinding;
import cn.aiplatform.shared.error.BusinessException;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.stereotype.Repository;

/** Binding存储适配，只在基础设施使用Mapper/SQL。 */
@Repository
public class MybatisBindingStore implements BindingStore {
  /** 当前聚合Mapper。 */
  private final IdentityBindingMapper mapper;

  public MybatisBindingStore(IdentityBindingMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public IdentityBinding bySubject(String provider, String subject) {
    return domain(
        mapper.selectOne(
            new QueryWrapper<IdentityBindingEntity>()
                .eq("provider_key", provider)
                .eq("subject", subject)));
  }

  @Override
  public IdentityBinding byAccount(String accountId) {
    return domain(
        mapper.selectOne(
            new QueryWrapper<IdentityBindingEntity>().eq("auth_account_id", accountId)));
  }

  @Override
  public void insert(IdentityBinding value) {
    mapper.insert(entity(value));
  }

  @Override
  public void save(IdentityBinding value, long expected) {
    if (mapper.update(
            entity(value),
            new QueryWrapper<IdentityBindingEntity>().eq("id", value.id()).eq("version", expected))
        != 1) throw new BusinessException(AuthError.AUTH_VERSION_CONFLICT, "绑定已变化，请刷新");
  }

  private IdentityBinding domain(IdentityBindingEntity e) {
    if (e == null) return null;
    return new IdentityBinding(
        e.getId(),
        e.getAuthAccountId(),
        e.getProviderKey(),
        e.getIssuer(),
        e.getSubject(),
        e.getState(),
        e.getReason(),
        e.getCreatedBy(),
        e.getRevokedBy(),
        e.getCreatedAt(),
        e.getRevokedAt(),
        e.getVersion());
  }

  private IdentityBindingEntity entity(IdentityBinding value) {
    var e = new IdentityBindingEntity();
    e.setId(value.id());
    e.setAuthAccountId(value.authAccountId());
    e.setProviderKey(value.providerKey());
    e.setIssuer(value.issuer());
    e.setSubject(value.subject());
    e.setState(value.state());
    e.setReason(value.reason());
    e.setCreatedBy(value.createdBy());
    e.setRevokedBy(value.revokedBy());
    e.setCreatedAt(value.createdAt());
    e.setRevokedAt(value.revokedAt());
    e.setVersion(value.version());
    return e;
  }
}
