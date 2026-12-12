package cn.aiplatform.systemmanagement.internal.notice.infrastructure;

import cn.aiplatform.systemmanagement.internal.notice.application.NoticeStore.Notice;
import cn.aiplatform.systemmanagement.internal.notice.application.NoticeStore.Reader;
import cn.aiplatform.systemmanagement.internal.notice.application.NoticeStore.Status;
import cn.aiplatform.systemmanagement.internal.notice.application.NoticeStore.Summary;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 通知查询与写入映射；收件条件在 SQL 中统一执行，分页总数遵循同样条件。 */
@Mapper
public interface NoticeMapper {
  /** 列表摘要不读取正文。 */
  String SUMMARY = "n.id,n.title,n.audience,n.status,n.expires_at,n.published_at,n.version";

  /** 详情投影顺序与通知契约一致。 */
  String COLUMNS =
      "n.id,n.title,n.body,n.audience,n.status,n.expires_at,n.published_at,n.version,n.body_format,n.body_html,n.attachment_ids";

  /** 只关联本人已读状态。 */
  String READ_JOIN =
      " LEFT JOIN sys_notice_read r ON r.notice_id=n.id AND r.actor=#{reader.actor} ";

  /** 与 XML 查询共用已发布和指定对象过滤。 */
  String AUDIENCE =
      "n.deleted_at IS NULL AND n.status='PUBLISHED' AND (n.audience='ALL' OR EXISTS "
          + "(SELECT 1 FROM sys_notice_target t WHERE t.notice_id=n.id AND t.user_id=#{reader.userId}))";

  /** 个人读取和写入使用相同时间边界。 */
  String VISIBLE = AUDIENCE + " AND (n.expires_at IS NULL OR n.expires_at > #{reader.now})";

  /** MyBatis 动态 SQL 中使用 XML 转义。 */
  String VISIBLE_XML = AUDIENCE + " AND (n.expires_at IS NULL OR n.expires_at &gt; #{reader.now}) ";

  /**
   * @param id 通知标识
   * @return 通知数据或空
   */
  @Select(
      "SELECT "
          + COLUMNS
          + " FROM sys_notice n WHERE n.id=#{id} AND n.deleted_at IS NULL FOR UPDATE")
  Notice lock(String id);

  /**
   * @param id 通知标识
   * @param version 原版本
   * @param now UTC 删除时间
   * @return 受影响行数
   */
  @Update(
      """
      UPDATE sys_notice SET deleted_at=#{now},version=version+1
      WHERE id=#{id} AND version=#{version} AND deleted_at IS NULL
        AND (status IN ('DRAFT','WITHDRAWN') OR (status='PUBLISHED' AND expires_at <= #{now}))
      """)
  int deleteInactive(String id, long version, LocalDateTime now);

  /**
   * @param notice 待保存的草稿
   */
  @Insert(
      """
      INSERT INTO sys_notice(id,title,body,audience,status,expires_at,version,body_format,body_html,attachment_ids)
      VALUES(#{id},#{title},#{body},#{audience},#{status},#{expiresAt},#{version},#{bodyFormat},#{bodyHtml},#{attachmentIds})
      """)
  void insert(Notice notice);

  /**
   * @param notice 通知与原版本
   * @return 影响行数
   */
  @Update(
      """
      UPDATE sys_notice SET title=#{title},body=#{body},audience=#{audience},
        expires_at=#{expiresAt},body_format=#{bodyFormat},body_html=#{bodyHtml},
        attachment_ids=#{attachmentIds},version=version+1
      WHERE id=#{id} AND version=#{version} AND status='DRAFT'
      """)
  int edit(Notice notice);

  /**
   * @param notice 锁定后的原通知
   * @param status 目标状态
   * @param time 变更 UTC 时间
   * @param actor 变更主体
   * @return 影响行数
   */
  @Update(
      """
      UPDATE sys_notice SET status=#{status},version=version+1,
        published_at=IF(#{status}='PUBLISHED',#{time},published_at),
        published_by=IF(#{status}='PUBLISHED',#{actor},published_by),
        withdrawn_by=IF(#{status}='WITHDRAWN',#{actor},withdrawn_by)
      WHERE id=#{notice.id} AND version=#{notice.version} AND status=#{notice.status}
      """)
  int transition(Notice notice, Status status, LocalDateTime time, String actor);

  /**
   * @param id 通知标识
   */
  @Delete("DELETE FROM sys_notice_target WHERE notice_id=#{id}")
  void clearTargets(String id);

  /**
   * @param id 通知标识
   * @param users 非空指定用户列表
   */
  @Insert(
      """
      <script>
      INSERT INTO sys_notice_target(notice_id,user_id) VALUES
      <foreach collection="users" item="user" separator=",">(#{id},#{user})</foreach>
      </script>
      """)
  void insertTargets(String id, List<String> users);

  /**
   * @param id 通知标识
   * @return 固定受众名单
   */
  @Select("SELECT user_id FROM sys_notice_target WHERE notice_id=#{id} ORDER BY user_id")
  List<String> targets(String id);

  /**
   * @param page 数据库分页请求
   * @param state 状态筛选
   * @param now 截止时间判断基准
   * @return 管理分页
   */
  @Select(
      "<script>SELECT "
          + SUMMARY
          + ", FALSE AS `read` FROM sys_notice n WHERE n.deleted_at IS NULL "
          + "<choose>"
          + "<when test=\"state == 'EXPIRED'\">AND n.status='PUBLISHED' AND n.expires_at &lt;= #{now}</when>"
          + "<when test=\"state == 'PUBLISHED'\">AND n.status='PUBLISHED' AND (n.expires_at IS NULL OR n.expires_at &gt; #{now})</when>"
          + "<when test=\"state != null\">AND n.status=#{state}</when>"
          + "</choose> ORDER BY n.published_at DESC,n.id DESC</script>")
  IPage<Summary> management(Page<Summary> page, String state, LocalDateTime now);

  /**
   * @param page 数据库分页请求
   * @param reader 当前主体
   * @param unreadOnly 是否仅查看未读
   * @return 个人通知分页
   */
  @Select(
      "<script>SELECT "
          + SUMMARY
          + ", (r.notice_id IS NOT NULL) AS `read` FROM sys_notice n "
          + READ_JOIN
          + " WHERE "
          + VISIBLE_XML
          + "<if test=\"unreadOnly\"> AND r.notice_id IS NULL </if>"
          + " ORDER BY n.published_at DESC,n.id DESC</script>")
  IPage<Summary> inbox(Page<Summary> page, Reader reader, boolean unreadOnly);

  /**
   * @param id 通知标识
   * @param reader 当前主体
   * @return 可见通知或空
   */
  @Select("SELECT " + COLUMNS + " FROM sys_notice n WHERE n.id=#{id} AND " + VISIBLE)
  Notice visible(String id, Reader reader);

  /**
   * @param reader 当前主体
   * @return 该主体的未读数量
   */
  @Select(
      "SELECT COUNT(*) FROM sys_notice n "
          + READ_JOIN
          + " WHERE r.notice_id IS NULL AND "
          + VISIBLE)
  long unread(@Param("reader") Reader reader);

  /**
   * @param id 通知标识
   * @param reader 当前主体
   */
  @Insert(
      "INSERT INTO sys_notice_read(notice_id,actor,read_at) "
          + "SELECT n.id,#{reader.actor},#{reader.now} FROM sys_notice n WHERE n.id=#{id} AND "
          + VISIBLE
          + " ON DUPLICATE KEY UPDATE read_at=sys_notice_read.read_at")
  void read(String id, Reader reader);
}
