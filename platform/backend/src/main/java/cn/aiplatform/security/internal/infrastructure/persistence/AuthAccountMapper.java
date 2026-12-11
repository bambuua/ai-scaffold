package cn.aiplatform.security.internal.infrastructure.persistence;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** AuthAccount基础存储映射。 */
@Mapper
public interface AuthAccountMapper extends BaseMapper<AuthAccountEntity> {
  /**
   * 幂等建立元数据，不覆盖已有哈希。
   *
   * @param id 候选ID
   * @param kind 身份域
   * @param subjectId 业务标识
   * @param state 初始状态
   */
  @Insert(
      "INSERT INTO sys_auth_account(id,subject_kind,subject_id,password_state) VALUES(#{id},#{kind},#{subjectId},#{state}) ON DUPLICATE KEY UPDATE id=id")
  void insertIfAbsent(
      @Param("id") String id,
      @Param("kind") String kind,
      @Param("subjectId") String subjectId,
      @Param("state") String state);
}
