package cn.aiplatform.shared.security;

/** 只读可信主体桥接；由认证框架主体实现，禁止从HTTP参数构造授权身份。 */
public interface ActorIdentity {
  /**
   * 取得认证完成后可信的最小身份，不包含凭据/会话/角色集合。
   *
   * @return 主体域和普通用户ID
   */
  Subject actorSubject();

  /** 各业务可以使用的最小主体，不反向依赖认证模块内部类型。 */
  record Subject(
      /** USER或BOOTSTRAP。 */
      String kind,
      /** USER时为权威用户ID，BOOTSTRAP为空。 */
      String userId) {}
}
