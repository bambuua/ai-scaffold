package cn.aiplatform.organization.internal.interfaces.http.controller;

import cn.aiplatform.authorization.contract.AuthorizationPermissions;
import cn.aiplatform.organization.contract.OrganizationPermissions;
import cn.aiplatform.organization.internal.application.model.DictionaryOption;
import cn.aiplatform.organization.internal.application.port.OrganizationMetadata;
import cn.aiplatform.shared.audit.AuditLogEntry;
import cn.aiplatform.shared.security.ApiAccess;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 操作记录只读；用户和资源能力接入状态如实展示。 */
@RestController
@RequestMapping("/api/v1/organization-metadata")
public class OrganizationMetadataController {
  /** 组织字典与只读操作记录端口。 */
  private final OrganizationMetadata metadata;

  /** 公共审计查询，组织模块不实现保存、脱敏或存取映射。 */
  private final cn.aiplatform.shared.audit.AuditTrail audit;

  public OrganizationMetadataController(
      OrganizationMetadata metadata, cn.aiplatform.shared.audit.AuditTrail audit) {
    this.audit = audit;
    this.metadata = metadata;
  }

  /**
   * 读取当前启用的组织类型字典，不在用例硬编码类型值。
   *
   * @return 当前启用的类型字典选项。
   */
  @GetMapping("/dictionaries")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.INSTITUTION_READ,
      name = "读取当前启用的组织类型字典，不在用例硬编码类型值。")
  public List<DictionaryOption> dictionaries() {
    return metadata.dictionaries();
  }

  /**
   * 按对象筛选最近操作记录，限制数量且不提供修改接口。
   *
   * @return 有界只读且已脱敏的操作记录。
   * @param objectId 可空被操作对象标识，为空时查询授权范围内最近记录。
   * @param limit 当前页条数上限，必须符合平台边界。
   */
  @GetMapping("/audits")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.AUDIT_READ,
      name = "按对象筛选最近操作记录，限制数量且不提供修改接口。")
  public List<AuditLogEntry> audits(
      @RequestParam(required = false) String objectId,
      @RequestParam(defaultValue = "50") int limit) {
    return audit.recent("organization", objectId, limit);
  }

  /**
   * 返回真实接入能力和待消费事件摘要，不虚构外部结果。
   *
   * @return 真实接入状态及待消费事件摘要。
   */
  @GetMapping("/capabilities")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.INSTITUTION_READ,
      name = "返回真实接入能力和待消费事件摘要，不虚构外部结果。")
  public Map<String, Object> capabilities() {
    return Map.of(
        "members",
        true,
        "resources",
        false,
        "pendingEvents",
        metadata.pendingEvents(),
        "mode",
        "F01_BOOTSTRAP");
  }
}
