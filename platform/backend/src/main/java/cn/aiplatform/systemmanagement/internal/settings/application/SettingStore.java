package cn.aiplatform.systemmanagement.internal.settings.application;

import java.time.LocalDateTime;
import java.util.List;

/** 业务配置覆写值存取。 */
public interface SettingStore {
  /** 已保存的配置覆盖及版本。 */
  record Value(String key, String text, long version, LocalDateTime updatedAt, String updatedBy) {}

  /**
   * @return 已登记业务配置的覆盖值
   */
  List<Value> all();

  /**
   * @param key 配置键
   * @param value 新文本
   * @param version 原版本，0表示尚无覆写
   * @param actor 操作主体
   * @return 是否保存成功
   */
  boolean save(String key, String value, long version, String actor);
}
