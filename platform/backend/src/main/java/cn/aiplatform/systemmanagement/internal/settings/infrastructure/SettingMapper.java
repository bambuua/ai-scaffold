package cn.aiplatform.systemmanagement.internal.settings.infrastructure;

import cn.aiplatform.systemmanagement.internal.settings.application.SettingStore;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 使用绑定参数和乐观版本更新配置。 */
@Mapper
public interface SettingMapper {
  /**
   * @return 当前覆写值
   */
  @Select(
      "SELECT setting_key AS `key`,value_text AS text,version,updated_at,updated_by FROM sys_setting_value")
  List<SettingStore.Value> all();

  /**
   * @param key 配置键
   * @param text 配置值
   * @param actor 操作主体
   * @return 写入行数
   */
  @Insert(
      "INSERT INTO sys_setting_value(setting_key,value_text,version,updated_by) VALUES(#{key},#{text},1,#{actor})")
  int insert(@Param("key") String key, @Param("text") String text, @Param("actor") String actor);

  /**
   * @param key 配置键
   * @param text 新值
   * @param version 原版本
   * @param actor 操作主体
   * @return 命中的版本行数
   */
  @Update(
      "UPDATE sys_setting_value SET value_text=#{text},version=version+1,updated_by=#{actor} WHERE setting_key=#{key} AND version=#{version}")
  int update(
      @Param("key") String key,
      @Param("text") String text,
      @Param("version") long version,
      @Param("actor") String actor);
}
