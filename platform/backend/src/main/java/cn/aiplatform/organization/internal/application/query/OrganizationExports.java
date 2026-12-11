package cn.aiplatform.organization.internal.application.query;

import cn.aiplatform.organization.internal.application.model.OrganizationFilter;
import cn.aiplatform.organization.internal.application.model.OrganizationView;
import cn.aiplatform.organization.internal.application.port.OrganizationWorkbook;
import cn.aiplatform.organization.internal.domain.model.OrganizationKind;
import cn.aiplatform.organization.internal.domain.model.TransferAction;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 导出在一致读取事务内生成，不复用前端分页参数作为权限凭据。 */
@Service
public class OrganizationExports {
  /** 组织只读用例，返回类型化投影与页码页。 */
  private final OrganizationQueries queries;

  /** 基于成熟表格库的解析和输出能力，不承担组织写入。 */
  private final OrganizationWorkbook workbook;

  /** 文件成功生成后的最小摘要审计，失败不交付文件。 */
  private final AuditTrail audit;

  public OrganizationExports(
      OrganizationQueries queries, OrganizationWorkbook workbook, AuditTrail audit) {
    this.audit = audit;
    this.queries = queries;
    this.workbook = workbook;
  }

  /**
   * 在一致读取事务中输出授权范围内的组织工作簿，文本不作为公式执行。
   *
   * @return 可下载的纯文本XLSX工作簿内容。
   */
  @Transactional(readOnly = true, rollbackFor = Exception.class)
  public byte[] export() {
    return export(null, new OrganizationFilter(null, null, null, null, null, 1, 100));
  }

  /**
   * 按类型和列表筛选生成完整匹配集，补全引用编码但不混入额外行。
   *
   * @param kind 机构或部门；null仅表示不带筛选的全部可见导出
   * @param filter 数据库资源筛选，页码不用于导出
   * @return 已生成且完成摘要审计的XLSX字节
   */
  @Transactional(
      readOnly = true,
      rollbackFor = Exception.class,
      isolation = Isolation.REPEATABLE_READ)
  public byte[] export(OrganizationKind kind, OrganizationFilter filter) {
    var institutions =
        kind == OrganizationKind.DEPARTMENT
            ? List.<OrganizationView>of()
            : queries.export(OrganizationKind.INSTITUTION.name(), filter);
    var departments =
        kind == OrganizationKind.INSTITUTION
            ? List.<OrganizationView>of()
            : queries.export(OrganizationKind.DEPARTMENT.name(), filter);
    var orgIds = new HashSet<String>();
    var deptIds = new HashSet<String>();
    institutions.forEach(
        row -> {
          if (row.parentId() != null) orgIds.add(row.parentId());
        });
    departments.forEach(
        row -> {
          orgIds.add(row.institutionId());
          if (row.parentId() != null) deptIds.add(row.parentId());
        });
    byte[] content =
        workbook.export(
            institutions,
            departments,
            queries.codes(OrganizationKind.INSTITUTION.name(), orgIds),
            queries.codes(OrganizationKind.DEPARTMENT.name(), deptIds));
    var summary = new LinkedHashMap<String, Object>();
    summary.put("institutionCount", institutions.size());
    summary.put("departmentCount", departments.size());
    summary.put("scope", kind == null ? "ALL_VISIBLE" : kind.name());
    summary.put("institutionId", filter.institutionId());
    summary.put("parentId", filter.parentId());
    summary.put("hasKeyword", filter.keyword() != null && !filter.keyword().isBlank());
    summary.put("status", filter.status());
    summary.put("type", filter.type());
    summary.put("includeSubInstitutions", filter.includeSubInstitutions());
    audit.recordIndependent(
        AuditEvent.success(
            "organization", TransferAction.EXPORT_GENERATED.name(), "EXPORT", null, summary));
    return content;
  }

  /**
   * 生成空白版本模板，不在模板中泄露现有组织数据。
   *
   * @return 不含现有业务数据的导入模板字节。
   */
  public byte[] template() {
    return workbook.export(List.of(), List.of());
  }
}
