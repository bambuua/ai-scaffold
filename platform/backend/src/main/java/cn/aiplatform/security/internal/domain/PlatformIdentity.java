package cn.aiplatform.security.internal.domain;

/** 本地与OIDC框架主体共用的最小平台身份视图。 */
public interface PlatformIdentity extends cn.aiplatform.shared.security.ActorIdentity {
  @Override
  default cn.aiplatform.shared.security.ActorIdentity.Subject actorSubject() {
    return new cn.aiplatform.shared.security.ActorIdentity.Subject(
        platform().subjectKind().name(), platform().userId());
  }

  /**
   * 返回不含外部Token的身份。
   *
   * @return 平台身份
   */
  PlatformPrincipal platform();
}
