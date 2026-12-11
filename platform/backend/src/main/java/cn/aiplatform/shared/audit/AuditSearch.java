package cn.aiplatform.shared.audit;

import java.time.Instant;
import java.util.List;

/** 公共审计检索约定，业务调用方先执行授权。 */
public final class AuditSearch {
  private AuditSearch() {}

  /** 分类依照现存事件的受信模块和动作映射。 */
  public enum Category {
    AUTHENTICATION,
    SECURITY,
    OPERATION,
    OTHER
  }

  /** 已验证的 UTC 半开时间区间及组合筛选。 */
  public record Filter(
      Instant from,
      Instant until,
      Category category,
      String module,
      AuditOutcome result,
      String actor,
      String objectId,
      String traceId,
      int pageNum,
      int pageSize) {}

  /** 列表不读取详情摘要。 */
  public record Row(
      String id,
      String module,
      String actor,
      String action,
      String objectId,
      String objectType,
      String result,
      String traceId,
      Instant occurredAt,
      Category category) {}

  /** 与数据库筛选一致的分页总数及当前窗口。 */
  public record Page(
      List<Row> items, long total, int pageNum, int pageSize, Instant from, Instant until) {}

  /** 从确定的认证与安全事件得出的统计。 */
  public record Counts(long loginFailures, long securityRejections) {}
}
