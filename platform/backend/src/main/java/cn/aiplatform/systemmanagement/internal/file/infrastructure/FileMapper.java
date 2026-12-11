package cn.aiplatform.systemmanagement.internal.file.infrastructure;

import cn.aiplatform.systemmanagement.internal.file.application.FileStore.CleanupCandidate;
import cn.aiplatform.systemmanagement.internal.file.application.FileStore.Entry;
import cn.aiplatform.systemmanagement.internal.file.application.FileStore.Filter;
import cn.aiplatform.systemmanagement.internal.file.application.FileStore.NoticeReference;
import cn.aiplatform.systemmanagement.internal.file.application.FileStore.Status;
import cn.aiplatform.systemmanagement.internal.file.application.ObjectStorage.Verified;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 文件生命周期以条件更新约束，并与引用信息同一数据库查询。 */
@Mapper
public interface FileMapper {
  /** 共用文件列及引用计数。 */
  String COLUMNS =
      "f.id,f.owner_id,f.name,f.media_type,f.byte_size,f.driver,f.status,f.created_at,"
          + "(SELECT COUNT(*) FROM sys_file_reference r WHERE r.file_id=f.id) AS reference_count,"
          + "f.cleanup_attempts,f.cleanup_last_at,f.cleanup_next_at,f.cleanup_error";

  /**
   * @param id 文件标识
   * @param actor 所属主体
   * @param operation 幂等键
   * @param name 安全文件名
   * @param bytes 文件大小
   * @param driver 持久化驱动
   * @return 影响行数
   */
  @Insert(
      """
      INSERT INTO sys_file(id,owner_id,operation_key,name,byte_size,driver,status)
      VALUES(#{id},#{actor},#{operation},#{name},#{bytes},#{driver},'PENDING')
      """)
  int start(String id, String actor, String operation, String name, long bytes, String driver);

  /**
   * @param actor 所属主体
   * @param operation 幂等键
   * @return 原操作
   */
  @Select(
      "SELECT "
          + COLUMNS
          + ",NULL AS owner_username FROM sys_file f WHERE f.owner_id=#{actor} AND f.operation_key=#{operation}")
  Entry operation(String actor, String operation);

  /**
   * @param id 文件标识
   * @param actor 所属主体
   * @return 本人文件数据
   */
  @Select(
      "SELECT "
          + COLUMNS
          + ",NULL AS owner_username FROM sys_file f WHERE f.id=#{id} AND f.owner_id=#{actor}")
  Entry owned(String id, String actor);

  /**
   * @param id 文件标识
   * @return 并发操作期间锁定的文件
   */
  @Select(
      "SELECT " + COLUMNS + ",NULL AS owner_username FROM sys_file f WHERE f.id=#{id} FOR UPDATE")
  Entry lock(String id);

  /**
   * @param resource 公告标识
   * @return 引用的文件
   */
  @Select(
      "SELECT "
          + COLUMNS
          + ",NULL AS owner_username FROM sys_file f JOIN sys_file_reference r ON r.file_id=f.id "
          + "WHERE r.resource_type='NOTICE' AND r.resource_id=#{resource} ORDER BY f.id")
  List<Entry> attachments(String resource);

  /**
   * @param resource 需要替换引用的公告标识
   */
  @Delete("DELETE FROM sys_file_reference WHERE resource_type='NOTICE' AND resource_id=#{resource}")
  void clearAttachments(String resource);

  /**
   * @param resource 公告标识
   * @param ids 文件标识
   */
  @Insert(
      """
      <script>
      INSERT INTO sys_file_reference(resource_type,resource_id,file_id) VALUES
      <foreach collection="ids" item="id" separator=",">('NOTICE',#{resource},#{id})</foreach>
      </script>
      """)
  void insertAttachments(String resource, List<String> ids);

  /**
   * @param id 文件标识
   * @param result 校验结果
   * @return 影响行数
   */
  @Update(
      """
      UPDATE sys_file SET status='READY',media_type=#{result.mediaType},sha256=#{result.sha256}
      WHERE id=#{id} AND status='PENDING'
      """)
  int ready(String id, Verified result);

  /**
   * @param id 上传失败对象
   */
  @Update("UPDATE sys_file SET status='FAILED' WHERE id=#{id} AND status='PENDING'")
  void fail(String id);

  /**
   * @param id 文件标识
   * @param actor 所属主体
   * @return 影响行数
   */
  @Update(
      """
      UPDATE sys_file SET status='DELETE_PENDING',cleanup_next_at=NULL,cleanup_attempts=0,
        cleanup_error=NULL,cleanup_last_at=NULL
      WHERE id=#{id} AND owner_id=#{actor} AND status IN ('READY','FAILED')
      AND NOT EXISTS (SELECT 1 FROM sys_file_reference WHERE file_id=#{id})
      """)
  int markDeletion(String id, String actor);

  /**
   * @param cutoff 超时阈值
   * @param now 当前 UTC 时间
   * @param driver 当前存储驱动
   * @return 可尝试清理的文件
   */
  @Select(
      "SELECT f.id,f.status,f.cleanup_attempts AS attempts FROM sys_file f WHERE f.driver=#{driver} AND "
          + "(f.status='DELETE_PENDING' OR (f.status IN ('PENDING','FAILED') AND f.updated_at < #{cutoff})) "
          + "AND (f.cleanup_next_at IS NULL OR f.cleanup_next_at <= #{now}) "
          + "ORDER BY f.updated_at,f.id LIMIT 50")
  List<CleanupCandidate> cleanup(LocalDateTime cutoff, LocalDateTime now, String driver);

  /**
   * @param candidate 查询时的候选快照
   * @param now 当前 UTC 时间
   * @param next 退避截止时间
   * @return 认领的行数
   */
  @Update(
      """
      UPDATE sys_file SET cleanup_attempts=cleanup_attempts+1,cleanup_next_at=#{next},
        cleanup_last_at=#{now},cleanup_error=NULL,
        updated_at=updated_at
      WHERE id=#{candidate.id} AND status=#{candidate.status} AND cleanup_attempts=#{candidate.attempts}
        AND (cleanup_next_at IS NULL OR cleanup_next_at <= #{now})
      """)
  int claimCleanup(CleanupCandidate candidate, LocalDateTime now, LocalDateTime next);

  /**
   * @param candidate 本轮认领前的快照
   */
  @Update(
      """
      UPDATE sys_file SET cleanup_error='STORAGE_DELETE_FAILED',updated_at=updated_at
      WHERE id=#{id} AND status=#{status} AND cleanup_attempts=#{attempts}+1
      """)
  void cleanupFailed(CleanupCandidate candidate);

  /**
   * @param id 文件标识
   * @param driver 当前驱动
   * @return 重新排队的行数
   */
  @Update(
      """
      UPDATE sys_file SET status='DELETE_PENDING',cleanup_next_at=NULL,cleanup_error=NULL
      WHERE id=#{id} AND driver=#{driver} AND status IN ('DELETE_PENDING','FAILED')
        AND cleanup_error='STORAGE_DELETE_FAILED'
        AND NOT EXISTS (SELECT 1 FROM sys_file_reference WHERE file_id=#{id})
      """)
  int retryCleanup(String id, String driver);

  /**
   * @param id 文件标识
   * @param status 清理前状态
   */
  @Update(
      "UPDATE sys_file SET status='DELETED',cleanup_next_at=NULL,cleanup_error=NULL WHERE id=#{id} AND status=#{status}")
  void cleaned(String id, Status status);

  /**
   * @param page 数据库分页请求
   * @param actor 个人筛选
   * @param filter 文件筛选
   * @return 文件分页
   */
  @Select(
      "<script>SELECT "
          + COLUMNS
          + "<choose><when test=\"actor == null\">"
          + ",(SELECT CASE WHEN a.subject_kind='BOOTSTRAP' THEN a.subject_id ELSE u.username END"
          + " FROM sys_auth_account a LEFT JOIN sys_user u ON a.subject_kind='USER' AND u.id=a.subject_id"
          + " WHERE a.id=SUBSTRING(f.owner_id,6) AND LEFT(f.owner_id,5)='AUTH:') AS owner_username"
          + "</when><otherwise>,NULL AS owner_username</otherwise></choose>"
          + " FROM sys_file f WHERE f.status != 'DELETED'"
          + "<if test=\"actor != null\"> AND f.owner_id=#{actor} </if>"
          + "<if test=\"filter.keyword != null\"> AND LOCATE(#{filter.keyword},f.name) &gt; 0 </if>"
          + "<if test=\"filter.mediaType != null\"> AND f.media_type=#{filter.mediaType} </if>"
          + "<if test=\"filter.status != null\"> AND f.status=#{filter.status} </if>"
          + "<if test=\"filter.from != null\"> AND f.created_at &gt;= #{filter.from} </if>"
          + "<if test=\"filter.until != null\"> AND f.created_at &lt; #{filter.until} </if>"
          + " ORDER BY f.created_at DESC,f.id DESC</script>")
  IPage<Entry> page(Page<Entry> page, String actor, Filter filter);

  /**
   * @param page 数据库分页
   * @param id 文件标识
   * @return 通知引用摘要
   */
  @Select(
      """
      SELECT n.id,n.title,
        CASE WHEN n.status='PUBLISHED' AND n.expires_at <= UTC_TIMESTAMP(6)
          THEN 'EXPIRED' ELSE n.status END AS status
      FROM sys_file_reference r JOIN sys_notice n ON n.id=r.resource_id
      WHERE r.file_id=#{id} AND r.resource_type='NOTICE' AND n.deleted_at IS NULL
      ORDER BY n.id
      """)
  IPage<NoticeReference> noticeReferences(Page<?> page, String id);
}
