package cn.aiplatform.security.internal.application.port;

import cn.aiplatform.security.internal.domain.RegistrationApplication;
import cn.aiplatform.shared.web.PageResult;

/** 申请存储，不以申请代替业务用户。 */
public interface RegistrationStore {
  /**
   * 申请详情。
   *
   * @param id 申请ID
   * @return 快照或空
   */
  RegistrationApplication find(String id);

  /**
   * 待审同名申请。
   *
   * @param username 标准化账号
   * @return 快照或空
   */
  RegistrationApplication pending(String username);

  /**
   * 锁申请，必须在结构锁之后。
   *
   * @param id 申请ID
   * @return 快照或空
   */
  RegistrationApplication lock(String id);

  /**
   * 插入申请。
   *
   * @param value 新申请
   */
  void insert(RegistrationApplication value);

  /**
   * 保存审核结果。
   *
   * @param value 新版本
   * @param expected 旧版本
   */
  void save(RegistrationApplication value, long expected);

  /**
   * 数据库COUNT/LIMIT分页。
   *
   * @param keyword 账号/姓名关键词
   * @param state 可空状态
   * @param pageNum 页码
   * @param pageSize 条数
   * @return 申请页
   */
  PageResult<RegistrationApplication> page(String keyword, String state, int pageNum, int pageSize);
}
