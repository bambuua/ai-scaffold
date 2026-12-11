package cn.aiplatform.security.internal.domain;

import java.io.Serializable;
import java.security.Principal;

/** 可序列化的最小认证主体；不保存密码、Token、ORM实体或框架代理。 */
public record PlatformPrincipal(
    /** 稳定认证主体ID。 */
    String authAccountId,
    /** 身份域。 */
    SubjectKind subjectKind,
    /** 普通用户ID，引导域为空。 */
    String userId,
    /** 登录账号。 */
    String username,
    /** 显示姓名。 */
    String displayName,
    /** 凭据访问版本。 */
    long authEpoch,
    /** 用户业务访问版本。 */
    long userAccessVersion,
    /** 本次完成认证的UTC毫秒。 */
    long authenticatedAt,
    /** LOCAL_PASSWORD或OIDC。 */
    String loginMethod)
    implements Principal, Serializable, PlatformIdentity {
  @Override
  public String getName() {
    return "AUTH:" + authAccountId;
  }

  @Override
  public PlatformPrincipal platform() {
    return this;
  }
}
