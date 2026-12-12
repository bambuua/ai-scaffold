package cn.aiplatform.authorization.internal.scope.interfaces.http;

import cn.aiplatform.authorization.contract.AuthorizationPermissions;
import cn.aiplatform.authorization.internal.menu.interfaces.http.MenuController;
import cn.aiplatform.authorization.internal.scope.application.DataScopeCommands;
import cn.aiplatform.authorization.internal.scope.domain.DataScopeRule;
import cn.aiplatform.authorization.internal.scope.domain.DataScopeRule.ResourceType;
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

/** 角色数据范围维护的统一 HTTP 入口。 */
@RestController
@RequestMapping("/api/v1/roles/{id}/data-scopes")
public class DataScopeController {
  /**
   * 按草稿模拟一个资源类型，不写入任何授权。
   *
   * @param id 角色ID
   * @param input 草稿和预览条件
   * @return 预览对象分页
   */
  @org.springframework.web.bind.annotation.PostMapping("/preview")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_READ,
      name = "预览角色数据范围")
  public cn.aiplatform.shared.web.PageResult<
          cn.aiplatform.authorization.internal.scope.application.ScopeStore.Example>
      preview(@PathVariable String id, @Valid @RequestBody Preview input) {
    return commands.preview(
        id,
        input.resourceType(),
        input.rules(),
        input.exampleUserId(),
        input.pageNum(),
        input.pageSize(),
        input.open());
  }

  /** 预览请求由明确获授的接口处理。 */
  public record Preview(
      @NotNull DataScopeRule.ResourceType resourceType,
      @NotNull @Size(max = DataScopeRule.MAX_RULES) Set<@NotNull DataScopeRule> rules,
      String exampleUserId,
      int pageNum,
      int pageSize,
      boolean open) {}

  /**
   * @param id 角色标识
   * @param input 已配置范围的查询条件
   * @return 受限的目标明细页
   */
  @org.springframework.web.bind.annotation.PostMapping("/members")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_READ,
      name = "查看角色范围对象明细")
  public cn.aiplatform.shared.web.PageResult<
          cn.aiplatform.authorization.internal.scope.application.ScopeStore.Member>
      members(
          @PathVariable String id,
          @RequestBody
              cn.aiplatform.authorization.internal.scope.application.ScopeStore.MemberFilter
                  input) {
    return commands.members(id, input);
  }

  /** 角色数据规则维护服务。 */
  private final DataScopeCommands commands;

  public DataScopeController(DataScopeCommands commands) {
    this.commands = commands;
  }

  /**
   * 读取完整范围及版本。
   *
   * @param id 角色ID
   * @return 数据范围视图
   */
  @GetMapping
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_READ,
      name = "读取角色数据范围")
  public DataScopeCommands.View read(@PathVariable String id) {
    return commands.read(id);
  }

  /**
   * 保存经身份确认的完整配置。
   *
   * @param id 角色ID
   * @param tag 原授权版本
   * @param input 编辑草稿
   * @return 新授权版本
   */
  @PutMapping
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_PERMISSIONS,
      name = "保存角色数据范围")
  public Map<String, Long> save(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @Valid @RequestBody Input input) {
    return Map.of(
        "authRevision",
        commands.save(
            id, MenuController.version(tag), input.rules(), input.reason(), input.openTypes()));
  }

  /** 范围配置和审计依据。 */
  public record Input(
      @NotNull @Size(max = DataScopeRule.MAX_RULES) Set<@NotNull DataScopeRule> rules,
      @NotBlank @Size(min = 2, max = 200) String reason,
      @Size(max = 3) Set<@NotNull ResourceType> openTypes) {}
}
