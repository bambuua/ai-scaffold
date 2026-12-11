package cn.aiplatform.systemmanagement.internal.settings.domain;

import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import java.util.Arrays;

/** 仅此目录登记的展示配置可经管理接口修改。 */
public enum DisplaySetting {
  PLATFORM_NAME("platform.name", "平台显示名称", "显示在登录后的平台导航栏", "AI 研发平台", 1, 64),
  HOME_GUIDANCE("home.guidance", "首页使用说明", "显示在个人账户页面顶部", "", 0, 500);

  /** 稳定配置键，供持久化和客户端使用。 */
  private final String key;

  /** 可读配置名称。 */
  private final String label;

  /** 值的消费位置及维护用途。 */
  private final String description;

  /** 未覆写时由应用提供的值。 */
  private final String initial;

  /** 去除首尾空白后的最小长度。 */
  private final int min;

  /** 最大长度。 */
  private final int max;

  DisplaySetting(String key, String label, String description, String initial, int min, int max) {
    this.key = key;
    this.label = label;
    this.description = description;
    this.initial = initial;
    this.min = min;
    this.max = max;
  }

  /**
   * @return 配置键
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
   * @return 配置的业务用途
   */
  public String description() {
    return description;
  }

  /**
   * @return 发行默认值
   */
  public String initial() {
    return initial;
  }

  /**
   * @return 文本长度上限
   */
  public int max() {
    return max;
  }

  /**
   * @param key 已登记的配置键
   * @return 对应配置声明
   */
  public static DisplaySetting byKey(String key) {
    return Arrays.stream(values())
        .filter(rule -> rule.key.equals(key))
        .findFirst()
        .orElseThrow(() -> new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "配置项不存在"));
  }

  /**
   * @param raw 输入文本
   * @return 规范化后的业务值
   */
  public String sanitize(String raw) {
    if (raw == null || raw.strip().length() < min || raw.strip().length() > max)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "配置值长度超限");
    return raw.strip();
  }
}
