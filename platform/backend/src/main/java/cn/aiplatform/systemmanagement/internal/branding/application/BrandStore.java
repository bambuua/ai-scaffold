package cn.aiplatform.systemmanagement.internal.branding.application;

import java.util.List;

/** 只存储两种用途的当前图片和版本。 */
public interface BrandStore {
  /** 轻量状态，列表读取不加载图片。 */
  record State(String slot, String mediaType, long version) {}

  /** 已重新编码的媒体内容。 */
  record Image(String mediaType, byte[] bytes) {}

  /**
   * @return 已写入的品牌状态
   */
  List<State> states();

  /**
   * @param slot 用途键
   * @param version 图片地址中的配置版本
   * @return 匹配的图片或空
   */
  Image image(String slot, long version);

  /**
   * @param slot 用途键
   * @param version 原版本
   * @param image 新图片，恢复默认时为空
   * @return 是否提交成功
   */
  boolean save(String slot, long version, Image image);
}
