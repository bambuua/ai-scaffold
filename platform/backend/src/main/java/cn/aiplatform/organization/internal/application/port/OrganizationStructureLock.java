package cn.aiplatform.organization.internal.application.port;

/** 组织结构锁及修订号端口；所有层级和引用写入遵守同一事务协议。 */
public interface OrganizationStructureLock {
  /** 在当前事务先获取共享结构锁，所有结构及引用写入遵守同一协议。 */
  void lock();

  /**
   * 获取组织修订号，供导入预检识别数据变化。
   *
   * @return 当前全局组织修订号。
   */
  long revision();

  /** 持锁事务内递增修订号，与业务一起提交或回滚。 */
  void bumpRevision();
}
