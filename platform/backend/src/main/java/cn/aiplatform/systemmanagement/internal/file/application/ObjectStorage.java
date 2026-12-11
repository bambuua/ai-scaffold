package cn.aiplatform.systemmanagement.internal.file.application;

import java.io.InputStream;

/** 私有对象驱动契约，键由应用生成。 */
public interface ObjectStorage {
  /** 对象写入后得到的校验结果。 */
  record Verified(String mediaType, String sha256) {}

  /**
   * @return 持久化驱动标识
   */
  String driver();

  /**
   * @param key 服务器生成的对象键
   * @param name 清理后的文件名
   * @param bytes 声明文件长度
   * @param input 文件流，由调用者关闭
   * @return 内容验证结果
   */
  Verified put(String key, String name, long bytes, InputStream input);

  /**
   * @param key 服务器生成的对象键
   * @return 由调用者关闭的读取流
   */
  InputStream open(String key);

  /**
   * @param key 待幂等删除的对象键
   */
  void delete(String key);
}
