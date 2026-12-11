package cn.aiplatform.organization.internal.interfaces.http.controller;

import cn.aiplatform.organization.contract.OrganizationPermissions;
import cn.aiplatform.organization.internal.application.command.DepartmentCommands;
import cn.aiplatform.organization.internal.application.model.OrganizationFilter;
import cn.aiplatform.organization.internal.application.model.OrganizationView;
import cn.aiplatform.organization.internal.application.query.OrganizationQueries;
import cn.aiplatform.organization.internal.domain.model.OrganizationError;
import cn.aiplatform.organization.internal.interfaces.http.assembler.OrganizationHttpAssembler;
import cn.aiplatform.organization.internal.interfaces.http.request.CreateDepartmentRequest;
import cn.aiplatform.organization.internal.interfaces.http.request.MoveRequest;
import cn.aiplatform.organization.internal.interfaces.http.request.VersionRequest;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ApiAccess;
import cn.aiplatform.shared.web.PageResult;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** 部门资源入口，只协调请求和用例，不访问 Mapper 或数据库。 */
@RestController
@RequestMapping("/api/v1/departments")
public class DepartmentController {
  /** 部门写用例；所属机构不可通过编辑改变。 */
  private final DepartmentCommands commands;

  /** 组织只读用例，返回类型化投影与页码页。 */
  private final OrganizationQueries queries;

  public DepartmentController(DepartmentCommands commands, OrganizationQueries queries) {
    this.commands = commands;
    this.queries = queries;
  }

  /**
   * 返回稳定页码页；parentId=ROOT 时只加载当前树根。
   *
   * @return 当前筛选和权限范围内的一页结果、总数及分页参数。
   * @param institutionId 部门唯一所属机构，创建后不可编辑改变。
   * @param parentId 同类型直接上级标识，空表示根。
   * @param keyword 可空名称或编码搜索词，使用参数绑定。
   * @param status 可空启用状态筛选，不是任意可写生命周期。
   * @param type 可空组织类型字典筛选。
   * @param pageNum 页码，从1开始。
   * @param pageSize 每页条数，允许1至100。
   * @param includeSubInstitutions 是否汇总下级机构的部门，默认包含全部下级。
   */
  @GetMapping
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.DEPARTMENT_READ,
      name = "返回稳定页码页；parentId=ROOT 时只加载当前树根。")
  public PageResult<OrganizationView> list(
      @RequestParam(required = false) String institutionId,
      @RequestParam(required = false) String parentId,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String type,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize,
      @RequestParam(defaultValue = "true") boolean includeSubInstitutions) {
    var page =
        queries.departments(
            new OrganizationFilter(
                institutionId,
                parentId,
                keyword,
                status,
                type,
                pageNum,
                pageSize,
                includeSubInstitutions));
    return new PageResult<>(page.items(), page.total(), page.pageNum(), page.pageSize());
  }

  /**
   * 新增成功返回完整详情及初始版本，未接入负责人不得设置。
   *
   * @return 新建后权威对象和版本。
   * @param request 已经边界校验的指令，授权身份来自服务器。
   */
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.DEPARTMENT_CREATE,
      name = "新增成功返回完整详情及初始版本，未接入负责人不得设置。")
  public OrganizationView create(@Valid @RequestBody CreateDepartmentRequest request) {
    if (request.institutionId() == null)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "必须选择所属机构");
    var value =
        commands.create(
            request.institutionId(),
            request.parentId(),
            OrganizationHttpAssembler.departmentFields(request));
    return queries.department(value.id());
  }

  /**
   * 返回组织详情及版本ETag，不存在或不可见时返回稳定错误。
   *
   * @return 组织详情及当前版本ETag。
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   */
  @GetMapping("/{id}")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.DEPARTMENT_READ,
      name = "返回组织详情及版本ETag，不存在或不可见时返回稳定错误。")
  public ResponseEntity<OrganizationView> detail(@PathVariable String id) {
    var value = queries.department(id);
    return ResponseEntity.ok().eTag(Long.toString(value.version())).body(value);
  }

  /**
   * 缺失字段保持原值，显式空值清除；版本必须与读取值一致。
   *
   * @return 提交后权威对象与新版本。
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   * @param patch 通过白名单和版本检查的部分更新输入。
   */
  @PatchMapping("/{id}")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.DEPARTMENT_UPDATE,
      name = "缺失字段保持原值，显式空值清除；版本必须与读取值一致。")
  public OrganizationView update(@PathVariable String id, @RequestBody JsonNode patch) {
    long version = OrganizationHttpAssembler.version(patch);
    var old = queries.department(id);
    commands.update(id, version, OrganizationHttpAssembler.mergeDepartment(old, patch));
    return queries.department(id);
  }

  /**
   * 提交层级调整指令，用例在锁内重复检查目标和版本。
   *
   * @return 成功调整层级后的权威结果。
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   * @param request 已经边界校验的指令，授权身份来自服务器。
   */
  @PostMapping("/{id}/move")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.DEPARTMENT_MOVE,
      name = "提交层级调整指令，用例在锁内重复检查目标和版本。")
  public OrganizationView move(@PathVariable String id, @Valid @RequestBody MoveRequest request) {
    commands.move(id, request.version(), request.parentId());
    return queries.department(id);
  }

  /**
   * 只启用当前节点；所属机构与祖先必须处于启用状态。
   *
   * @return 当前节点启用后的结果，不级联启用下级。
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   * @param request 已经边界校验的指令，授权身份来自服务器。
   */
  @PostMapping("/{id}/enable")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.DEPARTMENT_STATUS,
      name = "只启用当前节点；所属机构与祖先必须处于启用状态。")
  public OrganizationView enable(
      @PathVariable String id, @Valid @RequestBody VersionRequest request) {
    commands.enable(id, request.version(), request.reason());
    return queries.department(id);
  }

  /**
   * 停用前检查活动依赖和未知来源，不进行隐式级联。
   *
   * @return 通过全部依赖检查后的停用结果。
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   * @param request 已经边界校验的指令，授权身份来自服务器。
   */
  @PostMapping("/{id}/disable")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.DEPARTMENT_STATUS,
      name = "停用前检查活动依赖和未知来源，不进行隐式级联。")
  public OrganizationView disable(
      @PathVariable String id, @Valid @RequestBody VersionRequest request) {
    commands.disable(id, request.version(), request.reason());
    return queries.department(id);
  }

  /**
   * 删除前检查 ETag，事务内再校验引用与版本。
   *
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   * @param etag 双引号版本ETag，必须与当前版本一致。
   */
  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.DEPARTMENT_DELETE,
      name = "删除前检查 ETag，事务内再校验引用与版本。")
  public void delete(
      @PathVariable String id, @RequestHeader(value = "If-Match", required = false) String etag) {
    var old = queries.department(id);
    commands.delete(id, OrganizationHttpAssembler.etag(etag, old.version()));
  }

  /**
   * 用户管理未接入时明确返回能力不可用，不虚构成员结果。
   *
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   */
  @GetMapping("/{id}/members")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.DEPARTMENT_READ,
      name = "用户管理未接入时明确返回能力不可用，不虚构成员结果。")
  public void members(@PathVariable String id) {
    queries.department(id);
    throw new BusinessException(OrganizationError.ORG_CAPABILITY_UNAVAILABLE, "用户管理尚未接入");
  }
}
