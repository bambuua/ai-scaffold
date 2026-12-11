package cn.aiplatform.authorization.contract;

import cn.aiplatform.shared.security.ActorIdentity;

/** HTTP接口集合判定；菜单和按钮的展示授权不能替代此校验。 */
public interface ApiAuthorization {
  /**
   * 查询本次请求的精确接口授权，业务安全边界仍由动作权威校验。
   *
   * @param subject 已认证主体
   * @param method HTTP方法
   * @param path MVC路径模板，不是带参数的实际URL
   * @return 是否明确授权且接口仍启用
   */
  boolean allowed(ActorIdentity.Subject subject, String method, String path);
}
