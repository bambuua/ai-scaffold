package cn.aiplatform.user.internal.interfaces.http;

import cn.aiplatform.shared.audit.AuditLogEntry;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.security.ApiAccess;
import cn.aiplatform.shared.web.PageResult;
import cn.aiplatform.user.contract.UserPermissions;
import cn.aiplatform.user.internal.application.UserCommands;
import cn.aiplatform.user.internal.application.UserFilter;
import cn.aiplatform.user.internal.application.UserQueries;
import cn.aiplatform.user.internal.domain.UserAccount;
import cn.aiplatform.user.internal.domain.UserProfile;
import cn.aiplatform.user.internal.domain.UserStatus;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 用户HTTP边界；全部路径由现有安全配置保护为ORG_ADMIN。 */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {
  /** 用户写入用例。 */
  private final UserCommands commands;

  /** 只读用户查询。 */
  private final UserQueries queries;

  /** HTTP投影。 */
  private final UserPresenter presenter;

  /** 公共审计查询。 */
  private final AuditTrail audit;

  public UserController(
      UserCommands commands, UserQueries queries, UserPresenter presenter, AuditTrail audit) {
    this.commands = commands;
    this.queries = queries;
    this.presenter = presenter;
    this.audit = audit;
  }

  /**
   * 查询用户页。
   *
   * @param institutionId 可空机构
   * @param includeSubInstitutions 是否包含子机构
   * @param departmentId 可空部门
   * @param directOnly 是否直属
   * @param keyword 关键词
   * @param status 可空状态
   * @param pageNum 页码
   * @param pageSize 每页条数
   * @return 数据库分页结果
   */
  @GetMapping
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = UserPermissions.USER_READ,
      name = "查询用户页。")
  public PageResult<Map<String, Object>> list(
      @RequestParam(required = false) String institutionId,
      @RequestParam(defaultValue = "true") boolean includeSubInstitutions,
      @RequestParam(required = false) String departmentId,
      @RequestParam(defaultValue = "false") boolean directOnly,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize) {
    var page =
        queries.page(
            new UserFilter(
                institutionId,
                includeSubInstitutions,
                departmentId,
                directOnly,
                keyword,
                status,
                pageNum,
                pageSize));
    return new PageResult<>(
        presenter.views(page.items(), false), page.total(), page.pageNum(), page.pageSize());
  }

  /**
   * 详情包含ETag。
   *
   * @param id 用户ID
   * @return 管理详情
   */
  @GetMapping("/{id}")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = UserPermissions.USER_READ,
      name = "详情包含ETag。")
  public ResponseEntity<Map<String, Object>> detail(@PathVariable String id) {
    var a = queries.detail(id);
    return ResponseEntity.ok().eTag(Long.toString(a.version())).body(view(a));
  }

  /**
   * 建立无凭据账号。
   *
   * @param input 已校验创建输入
   * @return 新账号及Location
   */
  @PostMapping
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = UserPermissions.USER_CREATE,
      name = "建立无凭据账号。")
  public ResponseEntity<Map<String, Object>> create(@Valid @RequestBody CreateUserRequest input) {
    var a =
        commands.create(
            input.username(),
            input.institutionId(),
            input.departmentId(),
            new UserProfile(
                input.displayName(),
                input.employeeNo(),
                input.email(),
                input.phone(),
                input.description()));
    return ResponseEntity.created(java.net.URI.create("/api/v1/users/" + a.id())).body(view(a));
  }

  /**
   * 更新允许的资料字段。
   *
   * @param id 用户ID
   * @param input 资料与预期版本
   * @return 更新详情
   */
  @PatchMapping("/{id}")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = UserPermissions.USER_UPDATE,
      name = "更新允许的资料字段。")
  public Map<String, Object> update(
      @PathVariable String id, @Valid @RequestBody UpdateUserRequest input) {
    return view(
        commands.update(
            id,
            input.version(),
            new UserProfile(
                input.displayName(),
                input.employeeNo(),
                input.email(),
                input.phone(),
                input.description())));
  }

  /**
   * 调整唯一组织归属。
   *
   * @param id 用户ID
   * @param input 目标与原因
   * @return 当前详情
   */
  @PostMapping("/{id}/organization")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = UserPermissions.USER_ORGANIZATION_CHANGE,
      name = "调整唯一组织归属。")
  public Map<String, Object> move(
      @PathVariable String id, @Valid @RequestBody MoveUserRequest input) {
    return view(
        commands.move(
            id, input.version(), input.institutionId(), input.departmentId(), input.reason()));
  }

  /**
   * 停用用户。
   *
   * @param id 用户ID
   * @param input 版本与原因
   * @return 当前详情
   */
  @PostMapping("/{id}/disable")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = UserPermissions.USER_STATUS,
      name = "停用用户。")
  public Map<String, Object> disable(
      @PathVariable String id, @Valid @RequestBody UserReasonRequest input) {
    return view(commands.state(id, input.version(), UserStatus.DISABLED, input.reason(), null));
  }

  /**
   * 启用前重新校验组织。
   *
   * @param id 用户ID
   * @param input 版本
   * @return 当前详情
   */
  @PostMapping("/{id}/enable")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = UserPermissions.USER_STATUS,
      name = "启用前重新校验组织。")
  public Map<String, Object> enable(
      @PathVariable String id, @Valid @RequestBody EnableUserRequest input) {
    return view(commands.state(id, input.version(), UserStatus.ACTIVE, null, null));
  }

  /**
   * 注销是不可恢复的业务终态，不物理删除。
   *
   * @param id 用户ID
   * @param input 版本、原因与确认账号
   * @return 当前详情
   */
  @PostMapping("/{id}/close")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = UserPermissions.USER_STATUS,
      name = "注销是不可恢复的业务终态，不物理删除。")
  public Map<String, Object> close(
      @PathVariable String id, @Valid @RequestBody CloseUserRequest input) {
    return view(
        commands.state(
            id, input.version(), UserStatus.CLOSED, input.reason(), input.confirmUsername()));
  }

  /**
   * 分页查看归属历史。
   *
   * @param id 用户ID
   * @param pageNum 页码
   * @param pageSize 条数
   * @return 历史页
   */
  @GetMapping("/{id}/organization-history")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = UserPermissions.USER_READ,
      name = "分页查看归属历史。")
  public PageResult<Map<String, Object>> history(
      @PathVariable String id,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize) {
    var page = queries.history(id, pageNum, pageSize);
    return new PageResult<>(
        presenter.histories(page.items()), page.total(), page.pageNum(), page.pageSize());
  }

  /**
   * 使用公共审计，不另建用户审计表。
   *
   * @param id 用户ID
   * @return 最近100条受控记录
   */
  @GetMapping("/{id}/audits")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = UserPermissions.USER_READ,
      name = "使用公共审计，不另建用户审计表。")
  public List<AuditLogEntry> audits(@PathVariable String id) {
    queries.detail(id);
    return audit.recent("user", id, 100);
  }

  private Map<String, Object> view(UserAccount a) {
    return presenter.views(List.of(a), true).getFirst();
  }
}
