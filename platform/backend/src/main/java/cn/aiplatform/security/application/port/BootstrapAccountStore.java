package cn.aiplatform.security.application.port;

/** 引导账号存取契约，初始化用例不依赖 MyBatis 或数据库实现。 */
public interface BootstrapAccountStore {
  record Account(String username, String passwordHash) {}

  /**
   * 按标识读取权威记录，不存在返回空，由调用用例决定业务错误。
   *
   * @return 权威数据快照，不存在返回空。
   * @param username 经过边界校验的引导账号名称。
   */
  Account find(String username);

  /**
   * 读取引导账号数量，只用于首次初始化判定。
   *
   * @return 当前持久化引导账号数量。
   */
  int count();

  /**
   * 保存引导账号密码哈希，不在数据库保留明文密码。
   *
   * @param username 经过边界校验的引导账号名称。
   * @param passwordHash 安全密码哈希，不得持久化密码明文。
   */
  void create(String username, String passwordHash);

  /**
   * 更新原引导凭据，不复制到用户凭据表。
   *
   * @param username 既有引导用户名
   * @param hash 新编码密码
   */
  void changePassword(String username, String hash);
}
