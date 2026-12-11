package cn.aiplatform.organization.internal.infrastructure.adapter;

import cn.aiplatform.organization.api.OrganizationDirectory;
import cn.aiplatform.organization.internal.application.command.MutationSupport;
import cn.aiplatform.organization.internal.application.port.OrganizationStructureLock;
import cn.aiplatform.organization.internal.infrastructure.persistence.mapper.DepartmentMapper;
import cn.aiplatform.organization.internal.infrastructure.persistence.mapper.InstitutionMapper;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 公开组织校验适配；不向用户模块暴露组织内部实体和持久化对象。 */
@Service
public class OrganizationDirectoryService implements OrganizationDirectory {
  /** 已有组织校验能力。 */
  private final MutationSupport support;

  /** 与F01变更共用的事务结构锁。 */
  private final OrganizationStructureLock structure;

  /** 当前页机构名称批量查询。 */
  private final cn.aiplatform.organization.internal.infrastructure.persistence.mapper
          .InstitutionMapper
      institutions;

  /** 当前页部门名称批量查询。 */
  private final cn.aiplatform.organization.internal.infrastructure.persistence.mapper
          .DepartmentMapper
      departments;

  public OrganizationDirectoryService(
      MutationSupport support,
      OrganizationStructureLock structure,
      InstitutionMapper institutions,
      DepartmentMapper departments) {
    this.support = support;
    this.structure = structure;
    this.institutions = institutions;
    this.departments = departments;
  }

  @Override
  public Map<String, String> names(boolean department, Set<String> ids) {
    if (ids.isEmpty()) return Map.of();
    var result = new HashMap<String, String>();
    if (department) departments.selectByIds(ids).forEach(n -> result.put(n.getId(), n.getName()));
    else institutions.selectByIds(ids).forEach(n -> result.put(n.getId(), n.getName()));
    return result;
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
  public void lock() {
    structure.lock();
  }

  @Override
  public void validateAssignment(String institutionId, String departmentId) {
    try {
      support.activeInstitution(institutionId);
      if (departmentId != null) {
        var department = support.department(departmentId);
        if (!department.institutionId().equals(institutionId)) throw new IllegalArgumentException();
        support.departmentParent(null, departmentId, institutionId);
      }
    } catch (BusinessException | IllegalArgumentException e) {
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "机构、部门或其上级不可用，或部门不属于目标机构");
    }
  }

  @Override
  public void validateScopeAnchor(boolean department, String id) {
    if (department) validateAssignment(support.department(id).institutionId(), id);
    else validateAssignment(id, null);
  }

  @Override
  public boolean containsDepartment(String institutionId, String departmentId) {
    var department = departments.selectById(departmentId);
    return department != null && department.getInstitutionId().equals(institutionId);
  }
}
