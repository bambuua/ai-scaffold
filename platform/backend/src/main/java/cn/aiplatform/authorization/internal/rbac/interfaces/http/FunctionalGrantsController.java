package cn.aiplatform.authorization.internal.rbac.interfaces.http;

import static cn.aiplatform.authorization.contract.AuthorizationPermissions.RBAC_ROLE_PERMISSIONS;
import static cn.aiplatform.authorization.contract.AuthorizationPermissions.RBAC_ROLE_READ;

import cn.aiplatform.authorization.internal.rbac.application.FunctionalGrants;
import cn.aiplatform.shared.security.ApiAccess;
import jakarta.validation.Valid;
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

/** 面向中文功能配置的HTTP契约，兼容原集合API但不绕过原规则。 */
@RestController
@RequestMapping("/api/v1/roles/{id}/functional-grants")
public class FunctionalGrantsController {
  /** 功能授权的唯一组合用例。 */
  private final FunctionalGrants grants;

  public FunctionalGrantsController(FunctionalGrants grants) {
    this.grants = grants;
  }

  /**
   * 读取完整功能授权。
   *
   * @param id 角色ID
   * @return 当前集合及制品投影
   */
  @GetMapping
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = RBAC_ROLE_READ, name = "读取完整功能授权。")
  public Map<String, Object> read(@PathVariable String id) {
    return grants.read(id);
  }

  /**
   * 一次保存草稿全部显式变化。
   *
   * @param id 角色ID
   * @param tag 原授权版本
   * @param request 已确认的完整集合
   * @param frontend 浏览器构建摘要
   * @return 新授权版本
   */
  @PutMapping
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = RBAC_ROLE_PERMISSIONS,
      name = "一次保存草稿全部显式变化。")
  public Map<String, Object> save(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @Valid @RequestBody Save request,
      @RequestHeader(value = "X-Frontend-Catalog", required = false) String frontend) {
    throw new cn.aiplatform.shared.error.BusinessException(
        cn.aiplatform.shared.error.CommonCode.DATA_CONFLICT, "旧版动作集合写入已停用，请使用菜单、按钮、接口独立授权页面");
  }

  /** 完整显式集合，角色范围不可由前端私自扩大。 */
  public record Save(
      /** 菜单和按钮ID。 */
      @NotNull @Size(max = 1000) Set<@NotBlank String> menuIds,
      /** 业务操作。 */
      @NotNull @Size(max = 500) Set<@NotBlank String> permissionCodes,
      /** 业务依据。 */
      @NotBlank @Size(min = 2, max = 200) String reason,
      /** 草稿发行摘要。 */
      @NotBlank @Size(min = 64, max = 64) String catalogRevision) {}
}
