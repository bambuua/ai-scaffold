package cn.aiplatform.authorization.internal.grant.interfaces.http;

import cn.aiplatform.authorization.contract.AuthorizationPermissions;
import cn.aiplatform.authorization.contract.ResourceDefinition;
import cn.aiplatform.authorization.internal.grant.application.GrantStore;
import cn.aiplatform.authorization.internal.grant.application.InstanceGrants;
import cn.aiplatform.authorization.internal.menu.interfaces.http.MenuController;
import cn.aiplatform.shared.security.ApiAccess;
import cn.aiplatform.shared.web.PageResult;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 每条路由单独登记，业务模块仍需验证资源可见性。 */
@RestController
@RequestMapping("/api/v1/resource-grants")
public class InstanceGrantController {
  /** 双向授权维护用例。 */
  private final InstanceGrants service;

  public InstanceGrantController(InstanceGrants service) {
    this.service = service;
  }

  /**
   * @return 已接入类型和动作
   */
  @GetMapping("/types")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_READ,
      name = "查询实例授权类型")
  public List<InstanceGrants.Type> types() {
    return service.types();
  }

  /**
   * @param f 固定角色或对象
   * @return 当前授权页
   */
  @GetMapping
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_READ,
      name = "查询资源实例授权")
  public InstanceGrants.View read(@ModelAttribute GrantStore.Filter f) {
    return service.read(f);
  }

  /**
   * @param type 类型编码
   * @param keyword 关键词
   * @param pageNum 页码
   * @param pageSize 页容量
   * @return 业务允许授权的候选
   */
  @GetMapping("/candidates")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_PERMISSIONS,
      name = "检索可授权资源")
  public PageResult<ResourceDefinition.Option> candidates(
      @RequestParam String type,
      @RequestParam(defaultValue = "") String keyword,
      @RequestParam int pageNum,
      @RequestParam int pageSize) {
    return service.candidates(type, keyword, pageNum, pageSize);
  }

  /** 单一主体和对象的期望状态。 */
  public record Change(
      /** 授权关系唯一键。 */
      GrantStore.Target target,
      /** 该关系上的动作集合。 */
      Set<String> actions,
      /** 经校验的变更说明。 */
      String reason,
      /** 新增时禁止覆盖已有关系。 */
      boolean createOnly) {}

  /**
   * @param change 编辑内容
   * @param tag 原授权版本
   * @return 最新版本
   */
  @PutMapping
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_PERMISSIONS,
      name = "维护资源实例授权")
  public Map<String, Long> save(
      @RequestBody Change change, @RequestHeader(value = "If-Match", required = false) String tag) {
    return Map.of(
        "authRevision",
        service.save(
            change.target(),
            change.actions(),
            MenuController.version(tag),
            change.reason(),
            change.createOnly()));
  }
}
