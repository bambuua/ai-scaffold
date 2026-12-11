package cn.aiplatform.systemmanagement.internal.branding.domain;

import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import java.util.Arrays;

/** 登记真正由页面消费的品牌图片及解码边界。 */
public enum BrandSlot {
  LOGO("brand.logo", "系统 Logo", 1, 1024, 1048576),
  LOGIN_BACKGROUND("brand.login-background", "登录页背景图", 5, 6000, 12000000);

  /** 公开路径和存储共用的用途键。 */
  private final String key;

  /** 管理页展示名称。 */
  private final String label;

  /** 输入及重编码结果的 MiB 上限。 */
  private final int maxMib;

  /** 单边最大尺寸。 */
  private final int maxEdge;

  /** 总像素数上限。 */
  private final int maxPixels;

  BrandSlot(String key, String label, int maxMib, int maxEdge, int maxPixels) {
    this.key = key;
    this.label = label;
    this.maxMib = maxMib;
    this.maxEdge = maxEdge;
    this.maxPixels = maxPixels;
  }

  /**
   * @return 稳定用途键
   */
  public String key() {
    return key;
  }

  /**
   * @return 显示名称
   */
  public String label() {
    return label;
  }

  /**
   * @return 输入与输出字节上限
   */
  public int maxBytes() {
    return maxMib * 1024 * 1024;
  }

  /**
   * @return 单边像素限制
   */
  public int maxEdge() {
    return maxEdge;
  }

  /**
   * @return 总像素限制
   */
  public int maxPixels() {
    return maxPixels;
  }

  /**
   * @param key 用途键
   * @return 已登记用途
   */
  public static BrandSlot find(String key) {
    return Arrays.stream(values())
        .filter(slot -> slot.key.equals(key))
        .findFirst()
        .orElseThrow(() -> new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "品牌配置不存在"));
  }
}
