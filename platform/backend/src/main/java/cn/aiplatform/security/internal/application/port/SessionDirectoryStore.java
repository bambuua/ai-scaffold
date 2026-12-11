package cn.aiplatform.security.internal.application.port;

import cn.aiplatform.security.internal.domain.ManagedSession;
import cn.aiplatform.security.internal.domain.SessionStoreType;
import cn.aiplatform.shared.web.PageResult;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** 轻量在线目录与撤销标记；不保存或接管真正Session属性。 */
public interface SessionDirectoryStore {
  /**
   * 按非凭据管理ID查找。
   *
   * @param id 管理ID
   * @return 会话或空
   */
  ManagedSession find(String id);

  /**
   * 按真实仓库ID查找，仅后端使用。
   *
   * @param id 仓库会话ID
   * @return 目录或空
   */
  ManagedSession byRepositoryId(String id);

  /**
   * 在事务内锁定管理行。
   *
   * @param id 管理ID
   * @return 当前目录
   */
  ManagedSession lock(String id);

  /**
   * 登记认证成功会话。
   *
   * @param value 目录
   */
  void insert(ManagedSession value);

  /**
   * 只更新仍ACTIVE记录，不递增管理版本。
   *
   * @param id 目录ID
   * @param now 当前UTC
   * @param idleExpiry 新空闲截止
   */
  void touch(String id, LocalDateTime now, LocalDateTime idleExpiry);

  /**
   * 受版本保护更新撤销/结束状态。
   *
   * @param value 新快照
   * @param expected 旧版本
   */
  void save(ManagedSession value, long expected);

  /**
   * 某主体的有效目录。
   *
   * @param accountId 认证主体
   * @return 当前活动目录
   */
  List<ManagedSession> active(String accountId);

  /**
   * 管理列表由数据库分页；用户视图先聚合再LIMIT。
   *
   * @param grouped 是否按认证主体分组
   * @param accountId 可空认证主体筛选
   * @param keyword 账号/姓名筛选
   * @param kind 可空身份域
   * @param method 可空登录方式
   * @param ip 可空IP
   * @param store 当前选定仓库
   * @param pageNum 页码
   * @param pageSize 条数
   * @return 不包含真实仓库ID的投影页
   */
  PageResult<Map<String, Object>> page(
      boolean grouped,
      String accountId,
      String keyword,
      String kind,
      String method,
      String ip,
      SessionStoreType store,
      int pageNum,
      int pageSize);
}
