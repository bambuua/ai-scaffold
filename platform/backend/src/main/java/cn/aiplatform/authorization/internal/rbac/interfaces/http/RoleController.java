package cn.aiplatform.authorization.internal.rbac.interfaces.http;

import cn.aiplatform.authorization.contract.AuthorizationPermissions;
import cn.aiplatform.authorization.internal.menu.interfaces.http.MenuController;
import cn.aiplatform.authorization.internal.rbac.application.RoleCommands;
import cn.aiplatform.authorization.internal.rbac.application.RoleQueries;
import cn.aiplatform.authorization.internal.rbac.application.UserRoleCommands;
import cn.aiplatform.shared.security.ApiAccess;
import cn.aiplatform.shared.web.PageResult;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 角色配置HTTP边界；业务写用例再次限定引导域，成员身份有独立读取权限。 */
@RestController
@RequestMapping("/api/v1/roles")
public class RoleController {
  /** 资料及集合写入。 */
  private final RoleCommands commands;

  /** 只读角色及成员投影。 */
  private final RoleQueries queries;

  /** 成员批次写入。 */
  private final UserRoleCommands members;

  public RoleController(RoleCommands commands, RoleQueries queries, UserRoleCommands members) {
    this.commands = commands;
    this.queries = queries;
    this.members = members;
  }

  /**
   * 读取角色资料页。
   *
   * @param keyword 可空关键词
   * @param status 可空状态
   * @param kind 可空类型
   * @param pageNum 页码
   * @param pageSize 最大100
   * @return 精确分页
   */
  @GetMapping
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_READ,
      name = "读取角色资料页。")
  public PageResult<RoleView> list(
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String kind,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize) {
    var page = queries.page(keyword, status, kind, pageNum, pageSize);
    return new PageResult<>(
        page.items().stream().map(r -> RoleView.of(r.role(), r.memberCount())).toList(),
        page.total(),
        pageNum,
        pageSize);
  }

  /**
   * 读取角色资料版本。
   *
   * @param id 角色ID
   * @return 详情及资料ETag
   */
  @GetMapping("/{id}")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_READ,
      name = "读取角色资料版本。")
  public ResponseEntity<RoleView> detail(@PathVariable String id) {
    return response(id);
  }

  /**
   * 创建无授权角色。
   *
   * @param r 创建资料
   * @return 201及资料版本
   */
  @PostMapping
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_CREATE,
      name = "创建无授权角色。")
  public ResponseEntity<RoleView> create(@Valid @RequestBody RoleRequests.Create r) {
    var n = commands.create(r.code(), r.name(), r.description(), r.sortOrder());
    return ResponseEntity.status(201).eTag(Long.toString(n.version())).body(RoleView.of(n, 0));
  }

  /**
   * 修改角色资料。
   *
   * @param id 角色ID
   * @param tag 资料If-Match
   * @param r 可写字段
   * @return 最新资料
   */
  @PutMapping("/{id}")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_UPDATE,
      name = "修改角色资料。")
  public ResponseEntity<RoleView> update(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @Valid @RequestBody RoleRequests.Edit r) {
    commands.update(id, MenuController.version(tag), r.name(), r.description(), r.sortOrder());
    return response(id);
  }

  /**
   * 启停角色。
   *
   * @param id 角色ID
   * @param tag 原资料版本
   * @param r 状态/原因
   * @return 最新资料
   */
  @PostMapping("/{id}/status")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_STATUS,
      name = "启停角色。")
  public ResponseEntity<RoleView> status(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @Valid @RequestBody RoleRequests.Status r) {
    commands.status(id, MenuController.version(tag), r.status(), r.reason());
    return response(id);
  }

  /**
   * 删除无成员停用角色。
   *
   * @param id 角色ID
   * @param tag 资料版本
   * @param r 原因
   * @return 无响应体
   */
  @PostMapping("/{id}/delete")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_DELETE,
      name = "删除无成员停用角色。")
  public ResponseEntity<Void> delete(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @Valid @RequestBody RoleRequests.Reason r) {
    commands.delete(id, MenuController.version(tag), r.reason());
    return ResponseEntity.noContent().build();
  }

  /**
   * 读取完整明确授权集合。
   *
   * @param id 角色ID
   * @return 集合及全局授权ETag
   */
  @GetMapping("/{id}/permissions")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_READ,
      name = "读取完整明确授权集合。")
  public ResponseEntity<RoleQueries.GrantView> grants(@PathVariable String id) {
    var g = queries.permissions(id);
    return ResponseEntity.ok().eTag(Long.toString(g.authRevision())).body(g);
  }

  /**
   * 保存完整集合，不隐式扩大范围。
   *
   * @param id 角色ID
   * @param tag 原授权版本
   * @param r 集合及原因
   * @return 最新授权版本
   */
  @PutMapping("/{id}/permissions")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_PERMISSIONS,
      name = "保存完整集合，不隐式扩大范围。")
  public Map<String, Object> grants(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @Valid @RequestBody RoleRequests.Grants r) {
    throw new cn.aiplatform.shared.error.BusinessException(
        cn.aiplatform.shared.error.CommonCode.DATA_CONFLICT, "旧版动作集合写入已停用，请使用菜单、按钮、接口独立授权页面");
  }

  /**
   * 精确账号定位成员页，普通角色只读元数据不允许读取身份。
   *
   * @param id 角色ID
   * @param username 可空精确账号
   * @param pageNum 页码
   * @param pageSize 最大100
   * @return 分页及授权版本
   */
  @GetMapping("/{id}/members")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_MEMBER_READ,
      name = "精确账号定位成员页，普通角色只读元数据不允许读取身份。")
  public MembersPage members(
      @PathVariable String id,
      @RequestParam(required = false) String username,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize) {
    var m = queries.members(id, username, pageNum, pageSize);
    return new MembersPage(m.page().items(), m.page().total(), pageNum, pageSize, m.authRevision());
  }

  /**
   * 原子增减成员。
   *
   * @param id 自定义角色ID
   * @param tag 原授权版本
   * @param r 批次及原因
   * @return 最新授权版本
   */
  @PostMapping("/{id}/members")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_USER_ROLES,
      name = "原子增减成员。")
  public Map<String, Long> members(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @Valid @RequestBody RoleRequests.Members r) {
    return Map.of(
        "authRevision",
        members.members(
            id, r.addUserIds(), r.removeUserIds(), MenuController.version(tag), r.reason()));
  }

  private ResponseEntity<RoleView> response(String id) {
    var r = queries.detail(id);
    return ResponseEntity.ok()
        .eTag(Long.toString(r.version()))
        .body(RoleView.of(r, queries.memberCount(id)));
  }

  /** 成员页遵守统一分页字段，额外携带集合版本。 */
  public record MembersPage(
      /** 当前页关联及资料。 */
      java.util.List<RoleQueries.Member> items,
      /** 精确关联总数。 */
      long total,
      /** 页码。 */
      int pageNum,
      /** 条数。 */
      int pageSize,
      /** 授权集合版本。 */
      long authRevision) {}

  /**
   * 当前页候选的只读批量关联判断，不能据此执行授予。
   *
   * @param id 角色ID
   * @param input 最大100项候选
   * @return 已有关联用户ID
   */
  @PostMapping("/{id}/member-checks")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_MEMBER_READ,
      name = "当前页候选的只读批量关联判断，不能据此执行授予。")
  public java.util.Set<String> checkMembers(
      @PathVariable String id, @Valid @RequestBody MemberChecks input) {
    return queries.existingMembers(id, input.userIds());
  }

  /** 有界候选，只读查询仍使用CSRF保护。 */
  public record MemberChecks(
      /** 当前页候选用户。 */
      @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.Size(max = 100)
          java.util.Set<@jakarta.validation.constraints.NotBlank String> userIds) {}
}
