package cn.aiplatform.authorization.internal.resource.interfaces.http;

import cn.aiplatform.authorization.contract.AuthorizationPermissions;
import cn.aiplatform.authorization.internal.menu.interfaces.http.MenuController;
import cn.aiplatform.authorization.internal.resource.application.ResourceGrants;
import cn.aiplatform.shared.security.ApiAccess;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 菜单建议关联与角色独立授权的HTTP入口。 */
@RestController
@RequestMapping("/api/v1")
public class ResourceGrantsController {
  /** 独立集合应用用例。 */
  private final ResourceGrants grants;

  public ResourceGrantsController(ResourceGrants grants) {
    this.grants = grants;
  }

  /**
   * @param id 角色ID
   * @return 完整三类独立集合
   */
  @GetMapping("/roles/{id}/resource-grants")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_READ,
      name = "读取角色菜单、按钮和精确接口授权")
  public Map<String, Object> read(@PathVariable String id) {
    return grants.read(id);
  }

  /**
   * @param id 角色ID
   * @param tag 原授权版本
   * @param r 完整草稿
   * @return 新授权版本
   */
  @PutMapping("/roles/{id}/resource-grants")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_PERMISSIONS,
      name = "保存角色三类独立授权")
  public Map<String, Object> save(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @Valid @RequestBody Save r) {
    return Map.of(
        "authRevision",
        grants.save(
            id,
            MenuController.version(tag),
            r.menuRevision(),
            r.menuIds(),
            r.buttonIds(),
            r.apiIds(),
            r.reason()));
  }

  /**
   * @param id 页面或按钮ID
   * @return 接口候选及建议关联
   */
  @GetMapping("/menu-nodes/{id}/api-bindings")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.MENU_READ,
      name = "查看菜单或按钮关联接口")
  public Map<String, Object> bindings(@PathVariable String id) {
    return grants.bindings(id);
  }

  /**
   * @param id 页面或按钮ID
   * @param tag 原菜单版本
   * @param r 建议集合及原因
   * @return 新菜单版本
   */
  @PutMapping("/menu-nodes/{id}/api-bindings")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.MENU_UPDATE,
      name = "维护菜单或按钮关联接口")
  public Map<String, Object> bind(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @Valid @RequestBody Binding r) {
    return Map.of(
        "menuRevision", grants.bind(id, MenuController.version(tag), r.apiIds(), r.reason()));
  }

  /** 一次提交完整集合，关联同步不属于服务端隐式行为。 */
  public record Save(
      /** 完整菜单ID。 */
      @NotNull @Size(max = 1000) Set<@NotBlank String> menuIds,
      /** 完整按钮ID。 */
      @NotNull @Size(max = 1000) Set<@NotBlank String> buttonIds,
      /** 完整精确接口ID。 */
      @NotNull @Size(max = 2000) Set<@NotBlank String> apiIds,
      /** 菜单及关联版本。 */
      @Min(1) long menuRevision,
      /** 变更原因。 */
      @NotBlank @Size(min = 2, max = 200) String reason) {}

  /** 建议关联不修改任何角色授权。 */
  public record Binding(
      /** 完整建议接口ID。 */
      @NotNull @Size(max = 2000) Set<@NotBlank String> apiIds,
      /** 关联依据。 */
      @NotBlank @Size(min = 2, max = 200) String reason) {}
}
