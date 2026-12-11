package cn.aiplatform.systemmanagement.internal.file.application;

import java.time.LocalDateTime;
import java.util.List;

/** 文件元数据条件写入与分页契约。 */
public interface FileStore {
  /** 文件状态决定对象是否可以被下载或引用。 */
  enum Status {
    PENDING,
    READY,
    FAILED,
    DELETE_PENDING,
    DELETED
  }

  /** 文件可见元数据，不公开存储路径或内容摘要。 */
  record Entry(
      String id,
      String ownerId,
      String name,
      String mediaType,
      long byteSize,
      String driver,
      Status status,
      LocalDateTime createdAt,
      long referenceCount,
      int cleanupAttempts,
      LocalDateTime cleanupLastAt,
      LocalDateTime cleanupNextAt,
      String cleanupError,
      /** 管理视图可解析的上传账号，旧主体无法关联时为空。 */
      String ownerUsername) {}

  /** 数据库分页。 */
  record Result(List<Entry> records, long total, int pageNum, int pageSize) {}

  /** 可查看的通知引用摘要，包含通知标识、标题和状态。 */
  record NoticeReference(String id, String title, String status) {}

  /** 通知引用分页。 */
  record ReferencePage(List<NoticeReference> records, long total) {}

  /**
   * @param id 文件标识
   * @param pageNum 页码
   * @return 未删除的通知引用，每页 20 条
   */
  ReferencePage noticeReferences(String id, int pageNum);

  /** 文件筛选，时间使用 UTC 半开区间。 */
  record Filter(
      String keyword, String mediaType, Status status, LocalDateTime from, LocalDateTime until) {}

  /**
   * @param id 新文件标识
   * @param actor 文件所属主体
   * @param operation 幂等请求标识
   * @param name 安全文件名
   * @param bytes 文件字节数
   * @param driver 存储驱动
   * @return 插入成功或与已有操作冲突
   */
  boolean start(String id, String actor, String operation, String name, long bytes, String driver);

  /**
   * @param actor 文件所属主体
   * @param operation 幂等请求标识
   * @return 原请求的当前状态
   */
  Entry operation(String actor, String operation);

  /**
   * @param id 文件标识
   * @param actor 所属主体
   * @return 文件信息或空
   */
  Entry owned(String id, String actor);

  /**
   * @param id 文件标识
   * @return 已锁定文件或空
   */
  Entry lock(String id);

  /**
   * @param resource 公告标识
   * @return 当前引用文件
   */
  List<Entry> attachments(String resource);

  /**
   * @param resource 公告标识
   * @param ids 新文件引用
   */
  void replaceAttachments(String resource, List<String> ids);

  /**
   * @param id 文件标识
   * @param result 已完成对象验证信息
   * @return 是否完成状态更新
   */
  boolean ready(String id, ObjectStorage.Verified result);

  /**
   * @param id 上传失败的文件标识
   */
  void fail(String id);

  /**
   * @param id 文件标识
   * @param actor 所属主体
   * @return 是否进入待清理状态
   */
  boolean markDeletion(String id, String actor);

  /**
   * @param cutoff 上传超时阈值
   * @param now 当前 UTC 时间
   * @param driver 当前存储驱动
   * @return 一批待清理对象
   */
  List<CleanupCandidate> cleanup(LocalDateTime cutoff, LocalDateTime now, String driver);

  /** 后台清理所需的最小状态与尝试次数。 */
  record CleanupCandidate(String id, Status status, int attempts) {}

  /**
   * @param candidate 原文件状态及尝试次数
   * @param now 当前 UTC 时间
   * @param next 下一次允许尝试的时间
   * @return 是否成功认领
   */
  boolean claimCleanup(CleanupCandidate candidate, LocalDateTime now, LocalDateTime next);

  /**
   * @param candidate 本轮认领的清理对象
   */
  void cleanupFailed(CleanupCandidate candidate);

  /**
   * @param id 文件标识
   * @param driver 当前可用的存储驱动
   * @return 是否将一个失败的对象重新排队
   */
  boolean retryCleanup(String id, String driver);

  /**
   * @param id 文件标识
   * @param status 清理前状态
   */
  void cleaned(String id, Status status);

  /**
   * @param actor 个人范围；管理列表传空
   * @param filter 可选筛选条件
   * @param number 页码
   * @param size 页长
   * @return 可见文件分页
   */
  Result page(String actor, Filter filter, int number, int size);
}
