package cn.aiplatform.security.internal.application;

import cn.aiplatform.security.internal.application.port.AuthPolicyStore;
import cn.aiplatform.security.internal.domain.RegistrationMode;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 仅管理已确认注册策略，OIDC秘密仍由部署配置提供。 */
@Service
public class AuthPolicyService {
  /** 单行策略权威存储。 */
  private final AuthPolicyStore store;

  /** 公共审计。 */
  private final AuditTrail audit;

  /** 统一动作检查；后台内部调用同样受限，不影响本人退出/票据消费等独立流程。 */
  private final cn.aiplatform.shared.security.ActionGuard actions;

  public AuthPolicyService(
      AuthPolicyStore store, AuditTrail audit, cn.aiplatform.shared.security.ActionGuard actions) {
    this.actions = actions;
    this.store = store;
    this.audit = audit;
  }

  /**
   * 查询当前策略。
   *
   * @return 当前策略
   */
  public AuthPolicyStore.Policy current() {
    return store.find();
  }

  /**
   * 同事务修改策略及审计。
   *
   * @param mode 注册模式
   * @param version 读取版本
   * @param reason 原因
   * @return 新策略
   */
  @Transactional(rollbackFor = Exception.class)
  public AuthPolicyStore.Policy change(RegistrationMode mode, long version, String reason) {
    actions.requireCurrent("auth.policy.update");
    var current = store.lock();
    AuthChecks.version(version, current.version());
    if (mode == null) throw new BusinessException(CommonCode.VALIDATION_ERROR, "请选择注册策略");
    store.save(mode, version, AuthChecks.actor());
    audit.record(
        AuditEvent.success(
            "security",
            "POLICY_CHANGED",
            "AUTH_POLICY",
            "1",
            Map.of("mode", mode, "reason", AuthChecks.reason(reason))));
    return store.find();
  }
}
