package cn.aiplatform.organization.internal.application.query;

import cn.aiplatform.organization.internal.application.model.ImpactResult;
import cn.aiplatform.organization.internal.application.port.OrganizationReferenceInspector;
import cn.aiplatform.organization.internal.domain.model.OrganizationError;
import cn.aiplatform.organization.internal.domain.model.OrganizationKind;
import cn.aiplatform.organization.internal.domain.model.OrganizationStatus;
import cn.aiplatform.organization.internal.domain.repository.DepartmentRepository;
import cn.aiplatform.organization.internal.domain.repository.InstitutionRepository;
import cn.aiplatform.organization.internal.domain.service.HierarchyRules;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 检查真实子节点、资源引用和安装证据；查询结果不能替代写事务内重验。 */
@Service
public class OrganizationImpact {
  /** 机构权威存取端口；不暴露HTTP或数据库映射。 */
  private final InstitutionRepository institutions;

  /** 部门权威存取端口；负责独立部门表与版本更新。 */
  private final DepartmentRepository departments;

  /** 引用及安装证据检查端口，未知来源阻断破坏性操作。 */
  private final OrganizationReferenceInspector references;

  /** 组织退役前检查角色授予引用。 */
  private final cn.aiplatform.authorization.contract.OrganizationGrantReferences grants;

  public OrganizationImpact(
      InstitutionRepository institutions,
      DepartmentRepository departments,
      OrganizationReferenceInspector references,
      cn.aiplatform.authorization.contract.OrganizationGrantReferences grants) {
    this.institutions = institutions;
    this.departments = departments;
    this.references = references;
    this.grants = grants;
  }

  /**
   * 删除检查全部子节点和历史引用；停用检查活动依赖。
   *
   * @return 可见依赖、未知来源和是否可执行的结果。
   * @param kind 机构或部门类型标识，必须来自允许的类型集合。
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   * @param operation 待预览或校验的业务操作，不执行实际写入。
   */
  public ImpactResult inspect(String kind, String id, String operation) {
    boolean deleting = "delete".equals(operation);
    if (!deleting && !"disable".equals(operation))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "不支持的影响检查操作");
    var dependencies = new ArrayList<ImpactResult.Dependency>();
    if (OrganizationKind.INSTITUTION.name().equals(kind)) {
      if (institutions.find(id) == null)
        throw new BusinessException(OrganizationError.ORG_NOT_FOUND, "机构不存在");
      long children =
          institutions.all().stream()
              .filter(
                  n ->
                      id.equals(n.parentId())
                          && (deleting || OrganizationStatus.ACTIVE.equals(n.status())))
              .count();
      long depts =
          departments.all().stream()
              .filter(
                  n ->
                      id.equals(n.institutionId())
                          && (deleting || OrganizationStatus.ACTIVE.equals(n.status())))
              .count();
      if (children > 0)
        dependencies.add(new ImpactResult.Dependency("CHILD_INSTITUTION", children));
      if (depts > 0)
        dependencies.add(new ImpactResult.Dependency(OrganizationKind.DEPARTMENT.name(), depts));
    } else if (OrganizationKind.DEPARTMENT.name().equals(kind)) {
      if (departments.find(id) == null)
        throw new BusinessException(OrganizationError.ORG_NOT_FOUND, "部门不存在");
      long children =
          departments.all().stream()
              .filter(
                  n ->
                      id.equals(n.parentId())
                          && (deleting || OrganizationStatus.ACTIVE.equals(n.status())))
              .count();
      if (children > 0) dependencies.add(new ImpactResult.Dependency("CHILD_DEPARTMENT", children));
    } else throw new BusinessException(CommonCode.VALIDATION_ERROR, "组织类型无效");
    // 历史引用用于删除判断，活动引用用于停用判断，不混淆两者语义。
    if (deleting
        ? references.hasHistoricalReference(kind, id)
        : references.hasActiveReference(kind, id))
      dependencies.add(new ImpactResult.Dependency("RESOURCE_REFERENCE", 1));
    var unknown = references.unknownReferenceSources();
    return new ImpactResult(
        dependencies.isEmpty() && unknown.isEmpty(), dependencies, false, unknown);
  }

  /**
   * 移动只预览涉及范围并验证目标；执行时由写用例持锁后重复校验。
   *
   * @return 目标校验和受影响下级摘要，不执行实际移动。
   * @param kind 机构或部门类型标识，必须来自允许的类型集合。
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   * @param parentId 同类型直接上级标识，可空表示根节点。
   */
  public ImpactResult movePreview(String kind, String id, String parentId) {
    var dependencies = new ArrayList<ImpactResult.Dependency>();
    if (OrganizationKind.INSTITUTION.name().equals(kind)) {
      var current = institutions.find(id);
      if (current == null) throw new BusinessException(OrganizationError.ORG_NOT_FOUND, "机构不存在");
      HierarchyRules.validate(
          id,
          parentId,
          null,
          key -> {
            var n = institutions.find(key);
            return n == null
                ? null
                : new HierarchyRules.Ancestor(n.id(), n.parentId(), null, n.status());
          });
      dependencies.add(
          new ImpactResult.Dependency(
              "DIRECT_CHILD_INSTITUTION",
              institutions.all().stream().filter(n -> id.equals(n.parentId())).count()));
    } else if (OrganizationKind.DEPARTMENT.name().equals(kind)) {
      var current = departments.find(id);
      if (current == null) throw new BusinessException(OrganizationError.ORG_NOT_FOUND, "部门不存在");
      HierarchyRules.validate(
          id,
          parentId,
          current.institutionId(),
          key -> {
            var n = departments.find(key);
            return n == null
                ? null
                : new HierarchyRules.Ancestor(n.id(), n.parentId(), n.institutionId(), n.status());
          });
      dependencies.add(
          new ImpactResult.Dependency(
              "DIRECT_CHILD_DEPARTMENT",
              departments.all().stream().filter(n -> id.equals(n.parentId())).count()));
    } else throw new BusinessException(CommonCode.VALIDATION_ERROR, "组织类型无效");
    return new ImpactResult(true, dependencies, false, List.of());
  }

  /**
   * 写用例在结构锁事务内调用，避免仅依据过期预览执行。
   *
   * @param kind 机构或部门类型标识，必须来自允许的类型集合。
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   * @param operation 待预览或校验的业务操作，不执行实际写入。
   */
  public void requireAllowed(String kind, String id, String operation) {
    if ("delete".equals(operation) && grants.referenced("DEPARTMENT".equals(kind), id))
      throw new cn.aiplatform.shared.error.BusinessException(
          cn.aiplatform.shared.error.CommonCode.DATA_CONFLICT, "请先撤销该组织的角色授予");
    var result = inspect(kind, id, operation);
    if (!result.unknown().isEmpty())
      throw new BusinessException(
          OrganizationError.ORG_DEPENDENCY_UNKNOWN,
          "引用来源状态未知，无法执行操作",
          Map.of("sources", result.unknown()));
    if (!result.canProceed())
      throw new BusinessException(
          OrganizationError.ORG_DEPENDENCY_EXISTS,
          "存在未处理的下级或资源引用",
          Map.of("dependencies", result.visibleDependencies()));
  }
}
