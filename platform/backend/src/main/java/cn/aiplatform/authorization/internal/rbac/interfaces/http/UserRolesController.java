package cn.aiplatform.authorization.internal.rbac.interfaces.http;

import cn.aiplatform.authorization.contract.AuthorizationPermissions;
import cn.aiplatform.authorization.internal.menu.interfaces.http.MenuController;
import cn.aiplatform.authorization.internal.rbac.application.RoleQueries;
import cn.aiplatform.authorization.internal.rbac.application.UserRoleCommands;
import cn.aiplatform.shared.security.ApiAccess;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** 用户角色关联属于授权模块，F02只组合UI，不复制角色持久化。 */
@RestController
public class UserRolesController {
  /** 用户角色权威写入。 */
  private final UserRoleCommands commands;

  /** 只读当前集合与版本。 */
  private final RoleQueries queries;

  /** 多角色并集的只读来源，不提供额外授予入口。 */
  private final cn.aiplatform.authorization.internal.rbac.application.FunctionalGrants functional;

  public UserRolesController(
      UserRoleCommands commands,
      RoleQueries queries,
      cn.aiplatform.authorization.internal.rbac.application.FunctionalGrants functional) {
    this.commands = commands;
    this.queries = queries;
    this.functional = functional;
  }

  /**
   * 查看用户角色操作合并结果和来源。
   *
   * @param id 用户ID
   * @return 操作集合及来源角色
   */
  @GetMapping("/api/v1/users/{id}/effective-permissions")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_MEMBER_READ,
      name = "查看用户角色操作来源")
  public Map<String, Object> effective(@PathVariable String id) {
    return functional.userAccess(id);
  }

  /**
   * 查询当前角色集合。
   *
   * @param id 用户ID
   * @return 角色集合与授权ETag
   */
  @GetMapping("/api/v1/users/{id}/roles")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_MEMBER_READ,
      name = "查询当前角色集合。")
  public ResponseEntity<RoleQueries.UserRoleView> list(@PathVariable String id) {
    var v = queries.userRoles(id);
    return ResponseEntity.ok().eTag(Long.toString(v.authRevision())).body(v);
  }

  /**
   * 替换普通角色集合。
   *
   * @param id 用户ID
   * @param tag 授权原版本
   * @param r 完整集合及原因
   * @return 最新授权版本
   */
  @PutMapping("/api/v1/users/{id}/roles")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_USER_ROLES,
      name = "替换普通角色集合。")
  public Map<String, Long> replace(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @Valid @RequestBody RoleRequests.UserRoles r) {
    return Map.of(
        "authRevision", commands.replace(id, r.roleIds(), MenuController.version(tag), r.reason()));
  }
}
