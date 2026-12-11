package cn.aiplatform.authorization.internal.organization.interfaces.http;

import cn.aiplatform.authorization.contract.AuthorizationPermissions;
import cn.aiplatform.authorization.internal.menu.interfaces.http.MenuController;
import cn.aiplatform.authorization.internal.organization.application.OrganizationGrantStore.Member;
import cn.aiplatform.authorization.internal.organization.application.OrganizationGrants;
import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant;
import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant.Coverage;
import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant.OrgType;
import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant.Status;
import cn.aiplatform.shared.security.ApiAccess;
import cn.aiplatform.shared.web.PageResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 组织角色授权入口。公共安全链落实身份、近期认证和CSRF。 */
@RestController
@RequestMapping("/api/v1/organization-role-grants")
public class OrganizationGrantController {
  /** 组织授权业务用例。 */
  private final OrganizationGrants grants;

  public OrganizationGrantController(OrganizationGrants grants) {
    this.grants = grants;
  }

  /**
   * @param orgType 机构或部门
   * @param orgId 组织ID
   * @param pageNum 页码
   * @param pageSize 页大小
   * @return 授予页及授权版本
   */
  @GetMapping
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_READ,
      name = "读取组织角色授予")
  public OrganizationGrants.View page(
      @RequestParam OrgType orgType,
      @RequestParam String orgId,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize) {
    return grants.page(orgType, orgId, pageNum, pageSize);
  }

  /**
   * @param input 目标及分页参数
   * @return 覆盖成员示例
   */
  @PostMapping("/preview")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_READ,
      name = "预览组织授予覆盖成员")
  public PageResult<Member> preview(@Valid @RequestBody Preview input) {
    return grants.preview(
        new OrganizationGrants.Target(
            input.orgType(), input.orgId(), input.roleId(), input.coverage()),
        input.pageNum(),
        input.pageSize());
  }

  /**
   * @param input 目标及变更原因
   * @return 新授予
   */
  @PostMapping
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_PERMISSIONS,
      name = "新增组织角色授予")
  public ResponseEntity<OrganizationGrant> create(@Valid @RequestBody Create input) {
    return ResponseEntity.status(201)
        .body(
            grants.create(
                new OrganizationGrants.Target(
                    input.orgType(), input.orgId(), input.roleId(), input.coverage()),
                input.authRevision(),
                input.reason()));
  }

  /**
   * @param id 授予ID
   * @param tag 原规则版本
   * @param input 新状态与原因
   * @return 更新后的授予
   */
  @PutMapping("/{id}")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_PERMISSIONS,
      name = "修改组织角色授予")
  public OrganizationGrant update(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @Valid @RequestBody Update input) {
    return grants.update(
        id,
        MenuController.version(tag),
        input.authRevision(),
        input.coverage(),
        input.status(),
        input.reason());
  }

  /**
   * @param id 授予ID
   * @param tag 原规则版本
   * @param input 原授权版本和原因
   * @return 空响应
   */
  @DeleteMapping("/{id}")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.RBAC_ROLE_PERMISSIONS,
      name = "撤销组织角色授予")
  public ResponseEntity<Void> revoke(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @Valid @RequestBody Revoke input) {
    grants.revoke(id, MenuController.version(tag), input.authRevision(), input.reason());
    return ResponseEntity.noContent().build();
  }

  /** 新授予参数。 */
  public record Create(
      @NotNull OrgType orgType,
      @NotBlank String orgId,
      @NotBlank String roleId,
      @NotNull Coverage coverage,
      long authRevision,
      @NotBlank @Size(min = 2, max = 200) String reason) {}

  /** 覆盖预览参数。 */
  public record Preview(
      @NotNull OrgType orgType,
      @NotBlank String orgId,
      @NotBlank String roleId,
      @NotNull Coverage coverage,
      int pageNum,
      int pageSize) {}

  /** 保存覆盖或状态变更。 */
  public record Update(
      @NotNull Coverage coverage,
      @NotNull Status status,
      long authRevision,
      @NotBlank @Size(min = 2, max = 200) String reason) {}

  /** 撤销原因与版本。 */
  public record Revoke(long authRevision, @NotBlank @Size(min = 2, max = 200) String reason) {}
}
