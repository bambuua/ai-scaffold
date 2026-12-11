package cn.aiplatform.user.internal.application;

import cn.aiplatform.shared.web.PageResult;
import cn.aiplatform.user.internal.domain.UserAccount;
import cn.aiplatform.user.internal.domain.UserAction;
import java.util.Map;

/** 用户存储端口，应用层不得直接使用Mapper或SQL。 */
public interface UserStore {
  /**
   * 查找权威快照。
   *
   * @param id 用户ID
   * @return 用户或空
   */
  UserAccount find(String id);

  /**
   * 从当前请求可见范围内读取详情。
   *
   * @param id 用户ID
   * @return 可见用户或空
   */
  UserAccount findVisible(String id);

  /**
   * 插入用户并由数据库兜底账号唯一。
   *
   * @param account 新账号
   */
  void insert(UserAccount account);

  /**
   * 乐观锁更新，失败抛业务冲突。
   *
   * @param account 新快照，版本已经递增
   * @param expected 旧版本
   */
  void update(UserAccount account, long expected);

  /**
   * 数据库分页查询。
   *
   * @param filter 筛选
   * @return 当前页
   */
  PageResult<UserAccount> page(UserFilter filter);

  /**
   * 追加起始或变更归属历史。
   *
   * @param before 可空旧快照
   * @param after 新快照
   * @param reason 操作原因
   */
  void history(UserAccount before, UserAccount after, String reason);

  /**
   * 历史分页查询。
   *
   * @param id 用户ID
   * @param pageNum 页码
   * @param pageSize 条数
   * @return 历史页
   */
  PageResult<Map<String, Object>> history(String id, int pageNum, int pageSize);

  /**
   * 与用户写入同事务保存已有outbox事件。
   *
   * @param account 当前快照
   * @param action 稳定动作
   * @param before 可空旧快照
   */
  void event(UserAccount account, UserAction action, UserAccount before);
}
