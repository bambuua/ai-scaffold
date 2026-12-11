package cn.aiplatform.authorization.internal.rbac.application;

import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ActorIdentity;
import org.springframework.security.core.context.SecurityContextHolder;

/** 只从安全上下文读取框架可信主体，不从请求字段推断身份。 */
public final class AuthorizationActor {
  private AuthorizationActor() {}

  /**
   * 取得当前可信主体。
   *
   * @return 最小身份
   */
  public static ActorIdentity.Subject subject() {
    var a = SecurityContextHolder.getContext().getAuthentication();
    if (a == null || !a.isAuthenticated() || !(a.getPrincipal() instanceof ActorIdentity identity))
      throw new BusinessException(CommonCode.UNAUTHENTICATED, "请先登录");
    return identity.actorSubject();
  }
}
