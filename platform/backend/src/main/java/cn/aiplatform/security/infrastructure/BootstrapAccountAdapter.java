package cn.aiplatform.security.infrastructure;

import cn.aiplatform.security.application.port.BootstrapAccountStore;
import org.springframework.stereotype.Repository;

/** 引导账号的 MyBatis 存取适配，不返回密码明文。 */
@Repository
public class BootstrapAccountAdapter implements BootstrapAccountStore {
  /** 引导账号数据库映射，不保存密码明文。 */
  private final BootstrapUserMapper mapper;

  public BootstrapAccountAdapter(BootstrapUserMapper mapper) {
    this.mapper = mapper;
  }

  /**
   * 按标识读取权威记录，不存在返回空，由调用用例决定业务错误。
   *
   * @return 权威数据快照，不存在返回空。
   * @param username 经过边界校验的引导账号名称。
   */
  public Account find(String username) {
    return mapper.find(username);
  }

  /**
   * 读取引导账号数量，只用于首次初始化判定。
   *
   * @return 当前持久化引导账号数量。
   */
  public int count() {
    return mapper.count();
  }

  /**
   * 保存引导账号密码哈希，不在数据库保留明文密码。
   *
   * @param username 经过边界校验的引导账号名称。
   * @param hash 成熟密码编码器输出的哈希，不是明文。
   */
  public void create(String username, String hash) {
    mapper.insert(username, hash);
  }

  @Override
  public void changePassword(String username, String hash) {
    mapper.changePassword(username, hash);
  }
}
