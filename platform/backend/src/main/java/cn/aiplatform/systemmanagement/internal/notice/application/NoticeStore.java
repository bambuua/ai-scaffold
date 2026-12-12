package cn.aiplatform.systemmanagement.internal.notice.application;

import java.time.LocalDateTime;
import java.util.List;

/** 通知持久化契约，时间均以 UTC 读写。 */
public interface NoticeStore {
  /** 既有正文默认按纯文本解释。 */
  enum BodyFormat {
    TEXT,
    RICH_HTML
  }

  /** 发布时确定的通知受众。 */
  enum Audience {
    ALL,
    TARGETED
  }

  /** 持久化状态，过期由截止时间派生。 */
  enum Status {
    DRAFT,
    PUBLISHED,
    WITHDRAWN
  }

  /** 管理写入和详情所需的通知数据。 */
  record Notice(
      String id,
      String title,
      String body,
      Audience audience,
      Status status,
      LocalDateTime expiresAt,
      LocalDateTime publishedAt,
      long version,
      /** 版本化的正文解释方式。 */
      BodyFormat bodyFormat,
      /** 仅富文本使用，保存服务端清洗后的 HTML。 */
      String bodyHtml,
      /** 显式下载附件标识，旧记录为空。 */
      String attachmentIds) {}

  /** 个人查询所需的可信主体和服务器时间。 */
  record Reader(String actor, String userId, LocalDateTime now) {}

  /** 列表摘要不返回正文或收件名单。 */
  record Summary(
      String id,
      String title,
      Audience audience,
      Status status,
      LocalDateTime expiresAt,
      LocalDateTime publishedAt,
      long version,
      boolean read) {}

  /** 统一通知分页模型。 */
  record Result(List<Summary> records, long total, int pageNum, int pageSize) {}

  /**
   * @param notice 待保存的草稿
   */
  void insert(Notice notice);

  /**
   * @param id 通知标识
   * @return 已加行锁的通知，未找到返回空
   */
  Notice lock(String id);

  /**
   * @param id 已锁定的通知
   * @param version 客户端所见版本
   * @param now 删除时间
   * @return 是否标记非发布中通知为删除
   */
  boolean deleteInactive(String id, long version, LocalDateTime now);

  /**
   * @param notice 带原版本的草稿
   * @return 是否更新成功
   */
  boolean edit(Notice notice);

  /**
   * @param notice 原通知
   * @param status 目标状态
   * @param time 服务器 UTC 时间
   * @param actor 状态变更主体
   * @return 是否命中原版本
   */
  boolean transition(Notice notice, Status status, LocalDateTime time, String actor);

  /**
   * @param id 通知标识
   * @param users 已去重的收件用户
   */
  void replaceTargets(String id, List<String> users);

  /**
   * @param id 通知标识
   * @return 指定用户标识
   */
  List<String> targets(String id);

  /**
   * @param state 状态筛选，空表示全部
   * @param now 服务端时间
   * @param number 页码
   * @param size 每页行数
   * @return 管理页分页结果
   */
  Result management(String state, LocalDateTime now, int number, int size);

  /**
   * @param reader 当前访问主体
   * @param unreadOnly 是否仅显示未读
   * @param number 页码
   * @param size 每页行数
   * @return 可见通知分页
   */
  Result inbox(Reader reader, boolean unreadOnly, int number, int size);

  /**
   * @param id 通知标识
   * @param reader 当前访问主体
   * @return 可见通知详情
   */
  Notice visible(String id, Reader reader);

  /**
   * @param reader 当前访问主体
   * @return 未读通知总数
   */
  long unread(Reader reader);

  /**
   * @param id 通知标识
   * @param reader 当前访问主体
   */
  void read(String id, Reader reader);
}
