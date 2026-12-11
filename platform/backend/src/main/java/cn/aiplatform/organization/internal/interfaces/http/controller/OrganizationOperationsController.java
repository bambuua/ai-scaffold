package cn.aiplatform.organization.internal.interfaces.http.controller;

import cn.aiplatform.organization.contract.OrganizationPermissions;
import cn.aiplatform.organization.internal.application.model.ImpactResult;
import cn.aiplatform.organization.internal.application.model.OrganizationFilter;
import cn.aiplatform.organization.internal.application.model.OrganizationPage;
import cn.aiplatform.organization.internal.application.query.OrganizationImpact;
import cn.aiplatform.organization.internal.application.query.OrganizationQueries;
import cn.aiplatform.organization.internal.domain.model.OrganizationKind;
import cn.aiplatform.shared.security.ApiAccess;
import java.util.Locale;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 只读影响和组织选择器入口，不让前端预览代替服务端重验。 */
@RestController
@RequestMapping("/api/v1")
public class OrganizationOperationsController {
  /** 停用/删除依赖与移动影响检查；执行阶段必须持锁重验。 */
  private final OrganizationImpact impact;

  /** 组织只读用例，返回类型化投影与页码页。 */
  private final OrganizationQueries queries;

  public OrganizationOperationsController(OrganizationImpact impact, OrganizationQueries queries) {
    this.impact = impact;
    this.queries = queries;
  }

  /**
   * 返回操作影响，执行阶段仍在事务中再次校验。
   *
   * @return 当前可见依赖、未知来源和执行条件预览。
   * @param kind 机构或部门固定类型标识。
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   * @param operation 只读预览的业务操作类型。
   * @param targetParentId 移动目标上级，为空表示根。
   */
  @GetMapping("/organization-operations/{kind}/{id}/impact")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.INSTITUTION_READ,
      name = "返回操作影响，执行阶段仍在事务中再次校验。")
  public ImpactResult impact(
      @PathVariable String kind,
      @PathVariable String id,
      @RequestParam String operation,
      @RequestParam(required = false) String targetParentId) {
    return "move".equals(operation)
        ? impact.movePreview(kind.toUpperCase(Locale.ROOT), id, targetParentId)
        : impact.inspect(kind.toUpperCase(Locale.ROOT), id, operation);
  }

  /**
   * 选择器使用与列表相同的可见分页，避免固定100条截断候选。
   *
   * @return 授权范围内的组织候选页码页。
   * @param kind 机构或部门固定类型标识。
   * @param institutionId 部门唯一所属机构，创建后不可编辑改变。
   * @param parentId 同类型直接上级标识，空表示根。
   * @param keyword 可空名称或编码搜索词，使用参数绑定。
   * @param pageNum 页码，从1开始。
   * @param activeOnly 是否仅返回启用候选，仍受服务端授权约束。
   * @param pageSize 每页条数，允许1至100。
   */
  @GetMapping("/organization-options")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.INSTITUTION_READ,
      name = "选择器使用与列表相同的可见分页，避免固定100条截断候选。")
  public OrganizationPage options(
      @RequestParam(defaultValue = "INSTITUTION") String kind,
      @RequestParam(required = false) String institutionId,
      @RequestParam(required = false) String parentId,
      @RequestParam(required = false) String keyword,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "true") boolean activeOnly,
      @RequestParam(defaultValue = "100") int pageSize) {
    var f =
        new OrganizationFilter(
            institutionId,
            parentId,
            keyword,
            activeOnly ? "ACTIVE" : null,
            null,
            pageNum,
            pageSize);
    try {
      return OrganizationKind.valueOf(kind) == OrganizationKind.DEPARTMENT
          ? queries.departments(f)
          : queries.institutions(f);
    } catch (IllegalArgumentException failure) {
      throw new cn.aiplatform.shared.error.BusinessException(
          cn.aiplatform.shared.error.CommonCode.VALIDATION_ERROR, "组织类型无效");
    }
  }
}
