package cn.aiplatform.user.internal.infrastructure;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 使用已有outbox表追加用户事件，不复制组织事件存储。 */
@Mapper
public interface UserEventMapper {
  /**
   * 在当前事务追加事件。
   *
   * @param eventId 全局事件ID
   * @param userId 用户ID
   * @param version 成功后的版本
   * @param payload 无联系方式与凭据的事件JSON
   */
  @Insert(
      "INSERT INTO sys_outbox(id,aggregate_type,aggregate_id,aggregate_version,payload) VALUES(#{eventId},'USER',#{userId},#{version},#{payload})")
  void append(
      @Param("eventId") String eventId,
      @Param("userId") String userId,
      @Param("version") long version,
      @Param("payload") String payload);
}
