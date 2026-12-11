package cn.aiplatform.organization.internal.application.query;

import cn.aiplatform.organization.internal.application.model.OrganizationFilter;
import cn.aiplatform.organization.internal.application.model.OrganizationPage;
import cn.aiplatform.organization.internal.application.model.OrganizationView;
import cn.aiplatform.organization.internal.application.port.OrganizationReadPort;
import cn.aiplatform.organization.internal.domain.model.OrganizationKind;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 只读用例使用投影端口，数据库分页和聚合不泄露到应用层。 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class OrganizationQueries {
  /** 有界数据库投影查询端口，普通列表不全量加载目录。 */
  private final OrganizationReadPort read;

  public OrganizationQueries(OrganizationReadPort read) {
    this.read = read;
  }

  /**
   * 查询机构详情及当前路径，未知成员人数保持空值。
   *
   * @return 机构权威信息或对应只读投影。
   * @param id 稳定对象或任务标识，不存在或不可见应拒绝。
   */
  public OrganizationView institution(String id) {
    return read.detail(OrganizationKind.INSTITUTION.name(), id);
  }

  /**
   * 查询部门详情，基础设施返回稳定类型而非无类型Map。
   *
   * @return 部门权威信息或对应只读投影。
   * @param id 稳定对象或任务标识，不存在或不可见应拒绝。
   */
  public OrganizationView department(String id) {
    return read.detail(OrganizationKind.DEPARTMENT.name(), id);
  }

  /**
   * 按筛选在数据库分页，不在内存加载全树后截断。
   *
   * @return 机构页码页，包含当前条目、总数和分页参数。
   * @param filter 经过校验的分页与资源筛选条件。
   */
  public OrganizationPage institutions(OrganizationFilter filter) {
    return read.page(OrganizationKind.INSTITUTION.name(), filter);
  }

  /**
   * 按页码与筛选返回部门页，未接入成员能力保持未知。
   *
   * @return 部门页码页，成员未接入时人数为空。
   * @param filter 经过校验的分页与资源筛选条件。
   */
  public OrganizationPage departments(OrganizationFilter filter) {
    return read.page(OrganizationKind.DEPARTMENT.name(), filter);
  }

  /**
   * 导出有独立容量边界，不用于普通列表查询。
   *
   * @return 受最大容量约束的当前记录集合。
   * @param kind 机构或部门固定类型，必须来自允许集合。
   */
  public List<OrganizationView> all(String kind) {
    return read.export(kind);
  }

  /**
   * 按数据库条件导出完整匹配集，容量由存取端口约束。
   *
   * @param kind 机构或部门类型
   * @param filter 与列表相同的资源筛选
   * @return 匹配的完整只读结果，不按当前页截断
   */
  public List<OrganizationView> export(String kind, OrganizationFilter filter) {
    return read.export(kind, filter);
  }

  /**
   * 批量取得本次可见行引用的稳定编码。
   *
   * @param kind 机构或部门类型
   * @param ids 需要补充编码的引用ID
   * @return 引用ID至编码的映射
   */
  public Map<String, String> codes(String kind, Set<String> ids) {
    return read.codes(kind, ids);
  }
}
