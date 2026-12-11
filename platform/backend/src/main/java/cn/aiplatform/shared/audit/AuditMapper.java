package cn.aiplatform.shared.audit;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.time.Instant;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 全平台唯一审计存取映射，不依赖任何具体业务实体。 */
@Mapper
public interface AuditMapper {
  /** 读取公共字段，历史未知事件归入其他。 */
  String CATEGORY =
      """
      CASE WHEN module='security' AND action IN ('LOGIN','LOGIN_SUCCESS','LOGIN_FAILURE','LOGOUT','LOGOUT_ALL')
        THEN 'AUTHENTICATION'
        WHEN module='security' AND action='SECURITY' THEN 'SECURITY'
        WHEN module IN ('organization','user','security','authorization','systemmanagement')
          THEN 'OPERATION'
        ELSE 'OTHER' END
      """;

  /**
   * @param page 数据库分页
   * @param filter 审计筛选
   * @param actors 可匹配的审计主体标识
   * @return 审计列表和总数
   */
  @Select(
      "<script>SELECT id,module,actor,action,object_id,object_type,result,trace_id,occurred_at,"
          + CATEGORY
          + " AS category FROM sys_audit_log WHERE occurred_at &gt;= #{f.from} AND occurred_at &lt; #{f.until}"
          + "<if test='f.category != null'> AND ("
          + CATEGORY
          + ")=#{f.category}</if>"
          + "<if test='f.module != null'> AND module=#{f.module}</if>"
          + "<if test='f.result != null'> AND result=#{f.result}</if>"
          + "<if test='actors != null and !actors.isEmpty()'> AND actor IN "
          + "<foreach collection='actors' item='actor' open='(' separator=',' close=')'>#{actor}</foreach></if>"
          + "<if test='f.objectId != null'> AND object_id=#{f.objectId}</if>"
          + "<if test='f.traceId != null'> AND trace_id=#{f.traceId}</if>"
          + " ORDER BY occurred_at DESC,id DESC</script>")
  IPage<AuditSearch.Row> search(
      Page<AuditSearch.Row> page,
      @Param("f") AuditSearch.Filter filter,
      @Param("actors") List<String> actors);

  /**
   * @return 已出现的模块编码，按索引顺序读取
   */
  @Select("SELECT DISTINCT module FROM sys_audit_log ORDER BY module")
  List<String> modules();

  /**
   * @param id 审计记录标识
   * @return 历史记录或空
   */
  @Select(
      "SELECT id,module,actor,action,object_id,object_type,result,detail,trace_id,occurred_at FROM sys_audit_log WHERE id=#{id}")
  AuditLogEntry detail(String id);

  /**
   * @param from UTC 窗口起点
   * @param until UTC 窗口上界
   * @return 受信事件计数
   */
  @Select(
      """
      SELECT COUNT(CASE WHEN action='LOGIN_FAILURE' THEN 1 END) AS login_failures,
        COUNT(CASE WHEN action='SECURITY' THEN 1 END) AS security_rejections
      FROM sys_audit_log WHERE module='security' AND result='REJECTED'
        AND occurred_at >= #{from} AND occurred_at < #{until}
        AND action IN ('LOGIN_FAILURE','SECURITY')
      """)
  AuditSearch.Counts counts(Instant from, Instant until);

  /**
   * 保存已补充上下文并脱敏的记录。
   *
   * @param entry 完整审计记录，不可包含原始敏感值
   */
  @Insert(
      "INSERT INTO sys_audit_log(id,module,actor,action,object_id,object_type,result,detail,trace_id,occurred_at) VALUES(#{id},#{module},#{actor},#{action},#{objectId},#{objectType},#{result},#{detail},#{traceId},#{occurredAt})")
  void insert(AuditLogEntry entry);

  /**
   * 返回指定模块及对象的最近记录，不允许跨模块混查。
   *
   * @param module 已授权模块
   * @param objectId 可空对象ID
   * @param limit 最大条数，调用方已经校验1至100
   * @return 已脱敏、按时间倒序的最近记录
   */
  @Select(
      "<script>SELECT id,module,actor,action,object_id,object_type,result,detail,trace_id,occurred_at FROM sys_audit_log WHERE module=#{module} <if test='objectId != null'>AND object_id=#{objectId}</if> ORDER BY occurred_at DESC,id DESC LIMIT #{limit}</script>")
  List<AuditLogEntry> recent(String module, String objectId, int limit);
}
