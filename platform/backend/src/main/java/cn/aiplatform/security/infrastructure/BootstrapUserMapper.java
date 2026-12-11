package cn.aiplatform.security.infrastructure;

import cn.aiplatform.security.application.port.BootstrapAccountStore.Account;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 引导账号持久化只保存密码哈希，查询不返回其他企业数据。 */
@Mapper
public interface BootstrapUserMapper {

  /**
   * 按标识读取权威记录，不存在返回空，由调用用例决定业务错误。
   *
   * @return 权威数据快照，不存在返回空。
   * @param username 经过边界校验的引导账号名称。
   */
  @Select("SELECT username,password_hash FROM sys_bootstrap_user WHERE username=#{username}")
  Account find(String username);

  /**
   * 读取引导账号数量，只用于首次初始化判定。
   *
   * @return 当前持久化引导账号数量。
   */
  @Select("SELECT COUNT(*) FROM sys_bootstrap_user")
  int count();

  /**
   * 新增数据库记录，唯一和外键约束失败参与调用方事务回滚。
   *
   * @param username 经过边界校验的引导账号名称。
   * @param hash 成熟密码编码器输出的哈希，不是明文。
   */
  @Insert("INSERT INTO sys_bootstrap_user(username,password_hash) VALUES(#{username},#{hash})")
  void insert(@Param("username") String username, @Param("hash") String hash);

  /**
   * 修改已有引导密码。
   *
   * @param username 原用户名
   * @param hash 新编码
   */
  @Update("UPDATE sys_bootstrap_user SET password_hash=#{hash} WHERE username=#{username}")
  void changePassword(@Param("username") String username, @Param("hash") String hash);
}
