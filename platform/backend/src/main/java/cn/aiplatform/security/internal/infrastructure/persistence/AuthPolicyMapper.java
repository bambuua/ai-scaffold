package cn.aiplatform.security.internal.infrastructure.persistence;

import cn.aiplatform.security.internal.application.port.AuthPolicyStore.Policy;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 单行策略映射，版本保护由数据库更新条件执行。 */
@Mapper
public interface AuthPolicyMapper {
  /**
   * 读取当前策略。
   *
   * @return 当前策略
   */
  @Select("SELECT registration_mode,version FROM sys_auth_policy WHERE id=1")
  Policy find();

  /**
   * 锁定受理时点的策略。
   *
   * @return 当前策略
   */
  @Select("SELECT registration_mode,version FROM sys_auth_policy WHERE id=1 FOR UPDATE")
  Policy lock();

  /**
   * 乐观锁修改。
   *
   * @param mode 新模式
   * @param version 旧版本
   * @param actor 操作者
   * @return 更新条数
   */
  @Update(
      "UPDATE sys_auth_policy SET registration_mode=#{mode},version=version+1,updated_by=#{actor},updated_at=UTC_TIMESTAMP(6) WHERE id=1 AND version=#{version}")
  int change(
      @Param("mode") String mode, @Param("version") long version, @Param("actor") String actor);
}
