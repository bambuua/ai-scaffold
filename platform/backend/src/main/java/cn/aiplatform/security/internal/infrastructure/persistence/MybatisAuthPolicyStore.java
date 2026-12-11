package cn.aiplatform.security.internal.infrastructure.persistence;

import cn.aiplatform.security.internal.application.port.AuthPolicyStore;
import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.security.internal.domain.RegistrationMode;
import cn.aiplatform.shared.error.BusinessException;
import org.springframework.stereotype.Repository;

/** 注册策略的独立持久化适配。 */
@Repository
public class MybatisAuthPolicyStore implements AuthPolicyStore {
  /** 策略行映射。 */
  private final AuthPolicyMapper mapper;

  public MybatisAuthPolicyStore(AuthPolicyMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public Policy find() {
    return mapper.find();
  }

  @Override
  public Policy lock() {
    return mapper.lock();
  }

  @Override
  public void save(RegistrationMode mode, long expected, String actor) {
    if (mapper.change(mode.name(), expected, actor) != 1)
      throw new BusinessException(AuthError.AUTH_VERSION_CONFLICT, "注册策略已变化，请刷新");
  }
}
