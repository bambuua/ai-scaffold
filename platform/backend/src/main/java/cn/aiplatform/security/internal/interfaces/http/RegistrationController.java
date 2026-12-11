package cn.aiplatform.security.internal.interfaces.http;

import cn.aiplatform.security.contract.SecurityPermissions;
import cn.aiplatform.security.internal.application.RegistrationService;
import cn.aiplatform.security.internal.domain.RegistrationApplication;
import cn.aiplatform.shared.security.ApiAccess;
import cn.aiplatform.shared.web.PageResult;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 匿名提交与受保护审核共享业务规则，但不共享公开数据权限。 */
@RestController
@RequestMapping("/api/v1/registration-applications")
public class RegistrationController {
  /** 审核注册业务。 */
  private final RegistrationService registrations;

  public RegistrationController(RegistrationService registrations) {
    this.registrations = registrations;
  }

  /**
   * 公开受理统一响应。
   *
   * @param input 不含密码/组织/角色的申请
   * @return 通用受理结果
   */
  @PostMapping
  @ApiAccess(kind = ApiAccess.Kind.PUBLIC, name = "公开受理统一响应。")
  public ResponseEntity<Map<String, String>> submit(
      @Valid @RequestBody RegistrationRequests.Submit input) {
    registrations.submit(input.username(), input.displayName(), input.email(), input.description());
    return ResponseEntity.accepted().body(Map.of("message", "申请已接收，后续由管理员联系"));
  }

  /**
   * 管理审核列表。
   *
   * @param keyword 关键词
   * @param state 状态
   * @param pageNum 页码
   * @param pageSize 每页数量
   * @return 申请页
   */
  @GetMapping
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = SecurityPermissions.AUTH_REGISTRATION_READ,
      name = "管理审核列表。")
  public PageResult<RegistrationApplication> list(
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) String state,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize) {
    return registrations.page(keyword, state, pageNum, pageSize);
  }

  /**
   * 管理详情。
   *
   * @param id 申请ID
   * @return 详情
   */
  @GetMapping("/{id}")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = SecurityPermissions.AUTH_REGISTRATION_READ,
      name = "管理详情。")
  public RegistrationApplication detail(@PathVariable String id) {
    return registrations.detail(id);
  }

  /**
   * 指定合法唯一组织后通过。
   *
   * @param id 申请ID
   * @param input 版本、组织与原因
   * @return 处理结果
   */
  @PostMapping("/{id}/approve")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = SecurityPermissions.AUTH_REGISTRATION_APPROVE,
      name = "指定合法唯一组织后通过。")
  public RegistrationApplication approve(
      @PathVariable String id, @Valid @RequestBody RegistrationRequests.Approve input) {
    return registrations.approve(
        id, input.version(), input.institutionId(), input.departmentId(), input.reason());
  }

  /**
   * 拒绝不创建用户。
   *
   * @param id 申请ID
   * @param input 版本与原因
   * @return 处理结果
   */
  @PostMapping("/{id}/reject")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = SecurityPermissions.AUTH_REGISTRATION_REJECT,
      name = "拒绝不创建用户。")
  public RegistrationApplication reject(
      @PathVariable String id, @Valid @RequestBody RegistrationRequests.Reject input) {
    return registrations.reject(id, input.version(), input.reason());
  }
}
