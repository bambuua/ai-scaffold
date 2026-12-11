package cn.aiplatform.organization.internal.application.port;

import cn.aiplatform.organization.internal.application.model.OrganizationFilter;
import cn.aiplatform.organization.internal.application.model.OrganizationPage;
import cn.aiplatform.organization.internal.application.model.OrganizationView;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 有界查询投影端口，分页和聚合在存储适配中执行。 */
public interface OrganizationReadPort {
  /**
   * 按筛选和页码读取一页投影，结果必须遵守调用者的数据范围。
   *
   * @return 当前筛选和权限范围的一页结果、总数及分页参数。
   * @param kind 机构或部门类型标识，必须来自允许的类型集合。
   * @param filter 经过校验的查询条件，不能替代服务端授权范围。
   */
  OrganizationPage page(String kind, OrganizationFilter filter);

  /**
   * 按标识读取详情及版本ETag；不存在或不可见时返回统一业务错误。
   *
   * @return 对象详情及版本，缺失或不可见抛出稳定错误。
   * @param kind 机构或部门类型标识，必须来自允许的类型集合。
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   */
  OrganizationView detail(String kind, String id);

  /**
   * 生成当前授权范围内的完整组织工作簿，输出文本单元格而非公式。
   *
   * @return 可下载的纯文本XLSX工作簿内容。
   * @param kind 机构或部门类型标识，必须来自允许的类型集合。
   */
  default List<OrganizationView> export(String kind) {
    return export(kind, new OrganizationFilter(null, null, null, null, null, 1, 100));
  }

  /**
   * 按与列表相同的筛选在数据库导出有界结果，不应用页码截断。
   *
   * @param kind 机构或部门类型
   * @param filter 筛选条件，分页参数不用于导出
   * @return 最多10000条完整匹配记录，超出时拒绝
   */
  List<OrganizationView> export(String kind, OrganizationFilter filter);

  /**
   * 批量补充导出行引用的上级及所属机构编码，不把引用对象加入导出行。
   *
   * @param kind 机构或部门类型
   * @param ids 已授权引用ID集合
   * @return 引用ID至稳定编码的映射
   */
  Map<String, String> codes(String kind, Set<String> ids);
}
