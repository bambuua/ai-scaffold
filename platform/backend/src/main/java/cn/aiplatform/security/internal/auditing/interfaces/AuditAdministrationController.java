package cn.aiplatform.security.internal.auditing.interfaces;

import static cn.aiplatform.security.contract.SecurityPermissions.AUDIT_DETAIL;
import static cn.aiplatform.security.contract.SecurityPermissions.AUDIT_READ;
import static cn.aiplatform.security.contract.SecurityPermissions.SECURITY_OVERVIEW;

import cn.aiplatform.security.internal.auditing.application.AuditAdministration;
import cn.aiplatform.shared.audit.AuditOutcome;
import cn.aiplatform.shared.audit.AuditSearch;
import cn.aiplatform.shared.security.ApiAccess;
import java.time.Instant;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 按实际接口分别声明列表、详情和安全概览权限。 */
@RestController
public class AuditAdministrationController {
  /** 审计管理用例。 */
  private final AuditAdministration administration;

  /**
   * @param administration 已授权的审计用例
   */
  public AuditAdministrationController(AuditAdministration administration) {
    this.administration = administration;
  }

  /** 审计 URL 参数，时间使用 ISO-8601 UTC。 */
  public record Query(
      Instant from,
      Instant until,
      AuditSearch.Category category,
      String module,
      AuditOutcome result,
      String actor,
      String objectId,
      String traceId) {}

  /**
   * @param query 筛选字段
   * @param pageNum 页码
   * @param pageSize 每页记录数
   * @return 平台审计记录分页
   */
  @GetMapping("/api/v1/audit-logs")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = AUDIT_READ, name = "检索操作审计")
  public AuditAdministration.Listing list(
      @ModelAttribute Query query,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize) {
    return administration.list(
        new AuditSearch.Filter(
            query.from(),
            query.until(),
            query.category(),
            query.module(),
            query.result(),
            query.actor(),
            query.objectId(),
            query.traceId(),
            pageNum,
            pageSize));
  }

  /**
   * @param id 审计记录标识
   * @return 脱敏后的审计详情
   */
  @GetMapping("/api/v1/audit-logs/{id}")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = AUDIT_DETAIL, name = "查看审计详情")
  public AuditAdministration.Detail detail(@PathVariable UUID id) {
    return administration.detail(id.toString());
  }

  /**
   * @return 当前策略及可信事件统计
   */
  @GetMapping("/api/v1/security-overview")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = SECURITY_OVERVIEW, name = "查看安全概览")
  public AuditAdministration.Overview overview() {
    return administration.overview();
  }
}
