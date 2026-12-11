package cn.aiplatform.security.internal.application.port;

import cn.aiplatform.security.internal.domain.IdentityBinding;

/** 企业身份显式绑定存储。 */
public interface BindingStore {
  /**
   * 按外部身份查找。
   *
   * @param provider 配置提供方
   * @param subject 外部主体
   * @return 绑定或空
   */
  IdentityBinding bySubject(String provider, String subject);

  /**
   * 按内部认证主体查找。
   *
   * @param accountId 认证ID
   * @return 绑定或空
   */
  IdentityBinding byAccount(String accountId);

  /**
   * 插入首次绑定。
   *
   * @param value 绑定
   */
  void insert(IdentityBinding value);

  /**
   * 受版本保护更新状态。
   *
   * @param value 新快照
   * @param expected 旧版本
   */
  void save(IdentityBinding value, long expected);
}
