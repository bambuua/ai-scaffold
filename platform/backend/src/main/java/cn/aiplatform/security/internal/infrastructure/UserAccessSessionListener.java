package cn.aiplatform.security.internal.infrastructure;

import cn.aiplatform.security.internal.application.SessionManager;
import cn.aiplatform.security.internal.application.port.AccountStore;
import cn.aiplatform.security.internal.domain.SubjectKind;
import cn.aiplatform.user.api.UserAccessChanged;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** 只消费用户公开事件；目录撤销随原事务提交，仓库删除由会话服务提交后执行。 */
@Component
public class UserAccessSessionListener {
  /** 普通用户认证关联。 */
  private final AccountStore accounts;

  /** 统一会话撤销。 */
  private final SessionManager sessions;

  public UserAccessSessionListener(AccountStore accounts, SessionManager sessions) {
    this.accounts = accounts;
    this.sessions = sessions;
  }

  /**
   * 仅实际访问版本变化时撤销目录，未建立认证身份的用户不做额外写入。
   *
   * @param event 用户模块已完成的状态或组织变更
   */
  @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
  public void accessChanged(UserAccessChanged event) {
    var account = accounts.bySubject(SubjectKind.USER, event.userId());
    if (account != null) sessions.invalidate(account.id(), "USER_ACCESS_CHANGED");
  }
}
