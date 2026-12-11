package cn.aiplatform.shared.audit;

import cn.aiplatform.shared.error.FailureAudit;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Web及安全拒绝统一接入审计，公共入口不再依赖组织模块。 */
@Component
public class RequestFailureAudit implements FailureAudit {
  /** 公共审计能力，失败记录使用独立事务。 */
  private final AuditTrail audit;

  public RequestFailureAudit(AuditTrail audit) {
    this.audit = audit;
  }

  @Override
  public void rejected(String action, String code) {
    audit.recordIndependent(
        new AuditEvent(
            "SECURITY".equals(action) ? "security" : "http",
            action,
            null,
            null,
            AuditOutcome.REJECTED,
            Map.of("code", code)));
  }
}
