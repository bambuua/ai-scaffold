package cn.aiplatform.organization.internal.application.port;

import cn.aiplatform.organization.internal.application.model.ImportRow;
import cn.aiplatform.organization.internal.application.model.OrganizationView;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 表格处理技术端口，由成熟文件库提供解析和输出。 */
public interface OrganizationWorkbook {
  /**
   * 解析受限 XLSX，不执行公式、宏和外链；不写业务数据。
   *
   * @return 经过文件安全检查的候选导入行。
   * @param content 受上传和解压边界限制的工作簿内容。
   */
  List<ImportRow> parse(byte[] content);

  /**
   * 写出安全的纯文本单元格，允许空数据生成导入模板。
   *
   * @return 可下载的纯文本XLSX工作簿内容。
   * @param institutions 当前授权范围内的机构只读结果。
   * @param departments 当前授权范围内的部门只读结果，不是可写实体。
   */
  default byte[] export(List<OrganizationView> institutions, List<OrganizationView> departments) {
    return export(
        institutions,
        departments,
        institutions.stream()
            .collect(Collectors.toMap(OrganizationView::id, OrganizationView::code)),
        departments.stream()
            .collect(Collectors.toMap(OrganizationView::id, OrganizationView::code)));
  }

  /**
   * 输出筛选行并补全行外引用编码，不将引用对象混入结果。
   *
   * @param institutions 本次导出的机构行
   * @param departments 本次导出的部门行
   * @param institutionCodes 已授权机构引用编码
   * @param departmentCodes 已授权部门引用编码
   * @return 纯文本XLSX内容
   */
  byte[] export(
      List<OrganizationView> institutions,
      List<OrganizationView> departments,
      Map<String, String> institutionCodes,
      Map<String, String> departmentCodes);
}
