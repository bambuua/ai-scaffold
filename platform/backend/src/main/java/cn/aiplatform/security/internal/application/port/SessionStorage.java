package cn.aiplatform.security.internal.application.port;

/** 真正会话操作委托Spring Session，不由应用实现存储协议。 */
public interface SessionStorage {
  /**
   * 删除指定仓库会话，不返回敏感ID。
   *
   * @param repositoryId 仅服务器可见的会话ID
   */
  void delete(String repositoryId);

  /**
   * 核对指定会话是否仍存在。
   *
   * @param repositoryId 仅服务器可见的会话ID
   * @return 是否存在且未过期
   */
  boolean exists(String repositoryId);
}
