package cn.aiplatform.organization.internal.application.command;

import cn.aiplatform.organization.internal.application.port.OrganizationDictionary;
import cn.aiplatform.organization.internal.domain.model.Department;
import cn.aiplatform.organization.internal.domain.model.DepartmentFields;
import cn.aiplatform.organization.internal.domain.model.Institution;
import cn.aiplatform.organization.internal.domain.model.InstitutionFields;
import cn.aiplatform.organization.internal.domain.model.OrganizationError;
import cn.aiplatform.organization.internal.domain.model.OrganizationKind;
import cn.aiplatform.organization.internal.domain.repository.DepartmentRepository;
import cn.aiplatform.organization.internal.domain.repository.InstitutionRepository;
import cn.aiplatform.organization.internal.domain.service.HierarchyRules;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import org.springframework.stereotype.Component;

/** 写用例共用的纯检查协调，不选择数据表、不执行 SQL。 */
@Component
public class MutationSupport {
  /** 机构权威存取端口；不暴露HTTP或数据库映射。 */
  private final InstitutionRepository institutions;

  /** 部门权威存取端口；负责独立部门表与版本更新。 */
  private final DepartmentRepository departments;

  /** 当前启用字典校验端口，不把配置类型硬编码。 */
  private final OrganizationDictionary dictionary;

  /** 负责人候选由用户模块权威验证。 */
  private final cn.aiplatform.user.api.UserMembership members;

  public MutationSupport(
      InstitutionRepository institutions,
      DepartmentRepository departments,
      OrganizationDictionary dictionary,
      cn.aiplatform.user.api.UserMembership members) {
    this.institutions = institutions;
    this.departments = departments;
    this.dictionary = dictionary;
    this.members = members;
  }

  /**
   * 获取机构并以同一业务错误处理不存在，避免调用方依赖存储异常。
   *
   * @return 存在的机构领域对象；不存在抛出ORG_NOT_FOUND。
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   */
  public Institution institution(String id) {
    var value = institutions.find(id);
    if (value == null) throw new BusinessException(OrganizationError.ORG_NOT_FOUND, "机构不存在");
    return value;
  }

  /**
   * 获取部门权威信息；部门是否与目标机构一致由用例明确校验。
   *
   * @return 存在的部门领域对象；不存在抛出ORG_NOT_FOUND。
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   */
  public Department department(String id) {
    var value = departments.find(id);
    if (value == null) throw new BusinessException(OrganizationError.ORG_NOT_FOUND, "部门不存在");
    return value;
  }

  /**
   * 负责人必须由用户权威服务确认处于启用状态。
   *
   * @param fields 该业务对象独立的已规范化字段，不能改写编码或归属。
   * @param currentType 原类型编码，新建时为空
   */
  public void institutionFields(InstitutionFields fields, String currentType) {
    if (!java.util.Objects.equals(fields.typeCode(), currentType))
      dictionary.validateType(OrganizationKind.INSTITUTION.name(), fields.typeCode());
    requireUserCapability(fields.managerUserId());
  }

  /**
   * 部门字段使用独立模型，负责人由用户权威服务校验。
   *
   * @param fields 该业务对象独立的已规范化字段，不能改写编码或归属。
   * @param currentType 原类型编码，新建时为空
   */
  public void departmentFields(DepartmentFields fields, String currentType) {
    if (!java.util.Objects.equals(fields.typeCode(), currentType))
      dictionary.validateType(OrganizationKind.DEPARTMENT.name(), fields.typeCode());
    requireUserCapability(fields.managerUserId());
  }

  private void requireUserCapability(String id) {
    if (id != null && !members.active(id))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "负责人必须是启用用户");
  }

  /**
   * 校验机构完整祖先链，阻止循环和停用父级；新建时self可为空。
   *
   * @param self 当前对象标识，新建时为空，用于防止层级循环。
   * @param parent 可空目标上级标识，为空表示当前树的根。
   */
  public void institutionParent(String self, String parent) {
    HierarchyRules.validate(
        self,
        parent,
        null,
        id -> {
          var n = institutions.find(id);
          return n == null
              ? null
              : new HierarchyRules.Ancestor(n.id(), n.parentId(), null, n.status());
        });
  }

  /**
   * 校验部门父级及祖先属于同一机构，parent为空表示机构内根部门。
   *
   * @param self 当前对象标识，新建时为空，用于防止层级循环。
   * @param parent 可空目标上级标识，为空表示当前树的根。
   * @param institutionId 部门唯一所属机构标识，创建后不可通过编辑改变。
   */
  public void departmentParent(String self, String parent, String institutionId) {
    HierarchyRules.validate(
        self,
        parent,
        institutionId,
        id -> {
          var n = departments.find(id);
          return n == null
              ? null
              : new HierarchyRules.Ancestor(n.id(), n.parentId(), n.institutionId(), n.status());
        });
  }

  /**
   * 所属机构与其完整祖先链均需启用，避免停用机构下新增或启用部门。
   *
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   */
  public void activeInstitution(String id) {
    if (id == null || id.isBlank())
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "必须选择所属机构");
    institutionParent(null, id);
  }

  /**
   * 规范化人工操作原因，供HTTP及内部调用共同遵守审计边界。
   *
   * @param value 可空原始原因，不得超过500字
   * @return 去除首尾空白的原因；空白文本返回null
   */
  public String reason(String value) {
    if (value == null) return null;
    String normalized = value.strip();
    if (normalized.length() > 500)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "操作原因不能超过500字");
    return normalized.isEmpty() ? null : normalized;
  }
}
