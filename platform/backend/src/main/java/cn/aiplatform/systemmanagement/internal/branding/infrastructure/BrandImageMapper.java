package cn.aiplatform.systemmanagement.internal.branding.infrastructure;

import cn.aiplatform.systemmanagement.internal.branding.application.BrandStore.Image;
import cn.aiplatform.systemmanagement.internal.branding.application.BrandStore.State;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 品牌图片元数据和内容分离查询。 */
@Mapper
public interface BrandImageMapper {
  /**
   * @return 当前配置状态
   */
  @Select("SELECT slot,media_type,version FROM sys_brand_image ORDER BY slot")
  List<State> states();

  /**
   * @param slot 固定用途
   * @param version 当前版本
   * @return 当前可显示的图片
   */
  @Select(
      "SELECT media_type,image_bytes AS `bytes` FROM sys_brand_image WHERE slot=#{slot} AND version=#{version} AND media_type IS NOT NULL")
  Image image(String slot, long version);

  /**
   * @param slot 固定用途
   * @param media MIME 类型，空表示恢复默认
   * @param bytes 已重编码内容
   * @return 插入行数
   */
  @Insert(
      "INSERT INTO sys_brand_image(slot,media_type,image_bytes,version) VALUES(#{slot},#{media},#{bytes},1)")
  int insert(String slot, String media, byte[] bytes);

  /**
   * @param slot 固定用途
   * @param version 原版本
   * @param media MIME 类型，空表示恢复默认
   * @param bytes 已重编码内容
   * @return 命中版本的行数
   */
  @Update(
      "UPDATE sys_brand_image SET media_type=#{media},image_bytes=#{bytes},version=version+1 WHERE slot=#{slot} AND version=#{version}")
  int update(String slot, long version, String media, byte[] bytes);
}
