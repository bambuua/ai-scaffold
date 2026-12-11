package cn.aiplatform.organization.internal.application.command;

import cn.aiplatform.organization.internal.application.port.OrganizationCodeRegistry;
import cn.aiplatform.organization.internal.application.port.OrganizationMutationRecorder;
import cn.aiplatform.organization.internal.application.port.OrganizationStructureLock;
import cn.aiplatform.organization.internal.application.query.OrganizationImpact;
import cn.aiplatform.organization.internal.domain.model.Department;
import cn.aiplatform.organization.internal.domain.model.DepartmentFields;
import cn.aiplatform.organization.internal.domain.model.OrganizationAction;
import cn.aiplatform.organization.internal.domain.model.OrganizationError;
import cn.aiplatform.organization.internal.domain.model.OrganizationKind;
import cn.aiplatform.organization.internal.domain.model.OrganizationStatus;
import cn.aiplatform.organization.internal.domain.repository.DepartmentRepository;
import cn.aiplatform.organization.internal.domain.service.HierarchyRules;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 部门写用例，所有写入先持结构锁，审计事件与业务一起提交。 */
@Service
public class DepartmentCommands {
  /** 部门权威存取端口；负责独立部门表与版本更新。 */
  private final DepartmentRepository repository;

  /** 组织字段和祖先链检查协调，不执行数据库SQL。 */
  private final MutationSupport support;

  /** 结构锁必须先于层级和引用读取获取。 */
  private final OrganizationStructureLock structureLock;

  /** 编码唯一登记，删除后保留墓碑。 */
  private final OrganizationCodeRegistry codeRegistry;

  /** 与业务同事务追加审计和事件。 */
  private final OrganizationMutationRecorder recorder;

  /** 停用/删除依赖与移动影响检查；执行阶段必须持锁重验。 */
  private final OrganizationImpact impact;

  /** 统一动作权威；内部调用同样经过检查，不把Controller当作唯一授权边界。 */
  private final cn.aiplatform.shared.security.ActionGuard actions;

  public DepartmentCommands(
      DepartmentRepository repository,
      MutationSupport support,
      OrganizationStructureLock structureLock,
      OrganizationCodeRegistry codeRegistry,
      OrganizationMutationRecorder recorder,
      OrganizationImpact impact,
      cn.aiplatform.shared.security.ActionGuard actions) {
    this.actions = actions;
    this.repository = repository;
    this.support = support;
    this.structureLock = structureLock;
    this.codeRegistry = codeRegistry;
    this.recorder = recorder;
    this.impact = impact;
  }

  /**
   * 创建启用节点；父级、类型、全局编码和同级名称均在事务内校验。
   *
   * @return 新建后权威对象或创建结果，包含数据库生成的审计时间与版本。
   * @param institutionId 部门唯一所属机构标识，创建后不可通过编辑改变。
   * @param parentId 同类型直接上级标识，可空表示根节点。
   * @param fields 该业务对象独立的已规范化字段，不能改写编码或归属。
   */
  @Transactional(rollbackFor = Exception.class)
  public Department create(String institutionId, String parentId, DepartmentFields fields) {
    actions.requireCurrent("department.create");
    structureLock.lock();
    support.departmentFields(fields, null);
    support.activeInstitution(institutionId);
    support.departmentParent(null, parentId, institutionId);
    String id = UUID.randomUUID().toString();
    codeRegistry.reserveCode(OrganizationKind.DEPARTMENT.name(), fields.code());
    var value =
        new Department(
            id, institutionId, parentId, fields, OrganizationStatus.ACTIVE, 1, null, null);
    repository.insert(value);
    recorder.changed(
        OrganizationKind.DEPARTMENT.name(), id, 1, OrganizationAction.CREATED, null, value);
    return repository.find(id);
  }

  /**
   * 修改描述字段；编码及所属机构保持不变，版本冲突拒绝覆盖。
   *
   * @return 已提交更新后的权威结果，版本递增。
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   * @param expected 调用方读取的预期版本，过期时拒绝覆盖。
   * @param fields 该业务对象独立的已规范化字段，不能改写编码或归属。
   */
  @Transactional(rollbackFor = Exception.class)
  public Department update(String id, long expected, DepartmentFields fields) {
    actions.requireCurrent("department.update");
    structureLock.lock();
    var current = support.department(id);
    HierarchyRules.version(expected, current.version());
    if (!current.fields().code().equals(fields.code()))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "创建后不能修改编码");
    support.departmentFields(fields, current.fields().typeCode());
    var value =
        new Department(
            id,
            current.institutionId(),
            current.parentId(),
            fields,
            current.status(),
            expected + 1,
            current.createdAt(),
            current.updatedAt());
    repository.update(value, expected);
    recorder.changed(
        OrganizationKind.DEPARTMENT.name(),
        id,
        expected + 1,
        OrganizationAction.UPDATED,
        current,
        value);
    return repository.find(id);
  }

  /**
   * 移动当前节点，不改变标识、历史快照和所属机构。
   *
   * @return 已提交的层级调整结果，稳定标识和所属机构不变。
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   * @param expected 调用方读取的预期版本，过期时拒绝覆盖。
   * @param parentId 同类型直接上级标识，可空表示根节点。
   */
  @Transactional(rollbackFor = Exception.class)
  public Department move(String id, long expected, String parentId) {
    actions.requireCurrent("department.move");
    structureLock.lock();
    var current = support.department(id);
    HierarchyRules.version(expected, current.version());
    support.activeInstitution(current.institutionId());
    support.departmentParent(id, parentId, current.institutionId());
    var value =
        new Department(
            id,
            current.institutionId(),
            parentId,
            current.fields(),
            current.status(),
            expected + 1,
            current.createdAt(),
            current.updatedAt());
    repository.update(value, expected);
    recorder.changed(
        OrganizationKind.DEPARTMENT.name(),
        id,
        expected + 1,
        OrganizationAction.MOVED,
        current,
        value);
    return repository.find(id);
  }

  /**
   * 启用当前对象，不附加人工原因；仍执行完整事务与业务校验。
   *
   * @param id 待启用对象ID
   * @param expected 调用方读取的版本，必须匹配
   * @return 当前事务内写入后的对象快照
   */
  @Transactional(rollbackFor = Exception.class)
  public Department enable(String id, long expected) {
    actions.requireCurrent("department.status");
    return enable(id, expected, null);
  }

  /**
   * 启用仅作用当前节点；祖先不可用时阻断，不级联恢复。
   *
   * @return 仅当前节点启用后的权威结果。
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   * @param expected 调用方读取的预期版本，过期时拒绝覆盖。
   * @param reason 可空人工操作原因，最多500字，仅保存到业务审计。
   */
  @Transactional(rollbackFor = Exception.class)
  public Department enable(String id, long expected, String reason) {
    actions.requireCurrent("department.status");
    reason = support.reason(reason);
    structureLock.lock();
    var current = support.department(id);
    HierarchyRules.version(expected, current.version());
    if (!OrganizationStatus.DISABLED.equals(current.status()))
      throw new BusinessException(OrganizationError.ORG_INVALID_STATE, "当前组织不是停用状态");
    support.activeInstitution(current.institutionId());
    support.departmentParent(id, current.parentId(), current.institutionId());
    var value =
        new Department(
            id,
            current.institutionId(),
            current.parentId(),
            current.fields(),
            OrganizationStatus.ACTIVE,
            expected + 1,
            current.createdAt(),
            current.updatedAt());
    repository.update(value, expected);
    recorder.changed(
        OrganizationKind.DEPARTMENT.name(),
        id,
        expected + 1,
        OrganizationAction.ENABLED,
        current,
        value,
        reason);
    return repository.find(id);
  }

  /**
   * 停用当前对象，不附加人工原因；仍执行完整事务与业务校验。
   *
   * @param id 待停用对象ID
   * @param expected 调用方读取的版本，必须匹配
   * @return 当前事务内写入后的对象快照
   */
  @Transactional(rollbackFor = Exception.class)
  public Department disable(String id, long expected) {
    actions.requireCurrent("department.status");
    return disable(id, expected, null);
  }

  /**
   * 停用前在同一事务重验所有依赖；未知来源不能当作无引用。
   *
   * @return 通过所有依赖检查后的停用结果。
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   * @param expected 调用方读取的预期版本，过期时拒绝覆盖。
   * @param reason 可空人工操作原因，最多500字，仅保存到业务审计。
   */
  @Transactional(rollbackFor = Exception.class)
  public Department disable(String id, long expected, String reason) {
    actions.requireCurrent("department.status");
    reason = support.reason(reason);
    structureLock.lock();
    var current = support.department(id);
    HierarchyRules.version(expected, current.version());
    if (!OrganizationStatus.ACTIVE.equals(current.status()))
      throw new BusinessException(OrganizationError.ORG_INVALID_STATE, "当前组织不是启用状态");
    impact.requireAllowed(OrganizationKind.DEPARTMENT.name(), id, "disable");
    var value =
        new Department(
            id,
            current.institutionId(),
            current.parentId(),
            current.fields(),
            OrganizationStatus.DISABLED,
            expected + 1,
            current.createdAt(),
            current.updatedAt());
    repository.update(value, expected);
    recorder.changed(
        OrganizationKind.DEPARTMENT.name(),
        id,
        expected + 1,
        OrganizationAction.DISABLED,
        current,
        value,
        reason);
    return repository.find(id);
  }

  /**
   * 仅删除没有任何历史引用及子节点的对象，编码墓碑保留。
   *
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   * @param expected 调用方读取的预期版本，过期时拒绝覆盖。
   */
  @Transactional(rollbackFor = Exception.class)
  public void delete(String id, long expected) {
    actions.requireCurrent("department.delete");
    structureLock.lock();
    var current = support.department(id);
    HierarchyRules.version(expected, current.version());
    impact.requireAllowed(OrganizationKind.DEPARTMENT.name(), id, "delete");
    repository.delete(id, expected);
    recorder.changed(
        OrganizationKind.DEPARTMENT.name(),
        id,
        expected + 1,
        OrganizationAction.DELETED,
        current,
        null);
  }
}
