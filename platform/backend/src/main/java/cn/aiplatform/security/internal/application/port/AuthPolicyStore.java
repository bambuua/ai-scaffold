package cn.aiplatform.security.internal.application.port;

import cn.aiplatform.security.internal.domain.RegistrationMode;

/** 单行注册策略，不建立任意键值配置平台。 */
public interface AuthPolicyStore {
  /**
   * 注册策略快照。
   *
   * @param registrationMode 关闭或需审核的注册模式
   * @param version 管理并发版本
   */
  record Policy(RegistrationMode registrationMode, long version) {}

  /**
   * 获取策略。
   *
   * @return 策略
   */
  Policy find();

  /**
   * 在受理事务内锁定策略。
   *
   * @return 当前策略
   */
  Policy lock();

  /**
   * 乐观锁更新。
   *
   * @param mode 注册模式
   * @param expected 旧版本
   * @param actor 稳定操作者
   */
  void save(RegistrationMode mode, long expected, String actor);
}
