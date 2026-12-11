package cn.aiplatform.security.internal.application;

import cn.aiplatform.security.internal.application.port.AccountStore;
import cn.aiplatform.security.internal.domain.AuthAccount;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditOutcome;
import cn.aiplatform.shared.audit.AuditTrail;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 原子失败窗口独立提交，不因认证拒绝回滚计数或审计。 */
@Service
public class LoginAttempts {
  /** 认证计数权威行。 */
  private final AccountStore store;

  /** 公共失败审计。 */
  private final AuditTrail audit;

  public LoginAttempts(AccountStore store, AuditTrail audit) {
    this.store = store;
    this.audit = audit;
  }

  /**
   * 仅修改同一凭据版本的失败计数，不递增管理版本。
   *
   * @param snapshot 密码计算前元数据
   * @param success 密码是否匹配
   * @return 是否仍允许认证
   */
  @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
  public boolean record(AuthAccount snapshot, boolean success) {
    var current = store.lock(snapshot.id());
    var now = LocalDateTime.now(ZoneOffset.UTC);
    if (current == null || current.authEpoch() != snapshot.authEpoch()) return false;
    if (current.lockedUntil() != null && current.lockedUntil().isAfter(now)) return false;
    if (success) {
      store.save(
          current.toBuilder().failedCount(0).failureWindowStarted(null).lockedUntil(null).build(),
          current.version());
      return true;
    }
    int count =
        current.failureWindowStarted() == null
                || current.failureWindowStarted().isBefore(now.minusMinutes(15))
            ? 1
            : current.failedCount() + 1;
    var next =
        current.toBuilder()
            .failedCount(count)
            .failureWindowStarted(count == 1 ? now : current.failureWindowStarted())
            .lockedUntil(count >= 5 ? now.plusMinutes(15) : null)
            .build();
    store.save(next, current.version());
    audit.record(
        new AuditEvent(
            "security",
            "LOGIN_FAILURE",
            "AUTH_ACCOUNT",
            current.id(),
            AuditOutcome.REJECTED,
            Map.of("reasonCode", count >= 5 ? "TEMPORARILY_LOCKED" : "BAD_CREDENTIALS")));
    return false;
  }
}
