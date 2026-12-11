package cn.aiplatform.shared.error;

/** 失败审计端口，公共 Web 不依赖具体业务数据库。 */
public interface FailureAudit {
  /**
   * 失败记录不得泄露请求原文或凭据，业务失败不依赖调用方已回滚的事务。
   *
   * @param action 公共HTTP或安全动作标识，不限定组织业务。
   * @param code 稳定失败响应码，不是组织编码，不包含请求正文。
   */
  void rejected(String action, String code);
}
