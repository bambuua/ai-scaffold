package cn.aiplatform.security.internal.interfaces.http;

import cn.aiplatform.security.internal.domain.RegistrationMode;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 注册与审批输入，不允许匿名提交组织、权限或密码。 */
public final class RegistrationRequests {
  private RegistrationRequests() {}

  public record Submit(
      /** 申请的不可变登录账号，服务端统一标准化。 */
      @NotBlank @Size(max = 64) String username,
      /** 用户姓名。 */
      @NotBlank @Size(max = 100) String displayName,
      /** 待人工核验的联系邮箱，不作为身份合并依据。 */
      @NotBlank @Email @Size(max = 254) String email,
      /** 申请用途及说明。 */
      @NotBlank @Size(max = 500) String description) {}

  public record Approve(
      /** 读取时的并发版本，不允许覆盖其他管理员的更新。 */
      @NotNull @Min(0) Long version,
      /** 审核分配的唯一机构ID。 */
      @NotBlank @Size(max = 36) String institutionId,
      /** 可空部门ID，必须归属同一机构。 */
      @Size(max = 36) String departmentId,
      /** 人工核验依据及操作原因。 */
      @NotBlank @Size(max = 500) String reason) {}

  public record Reject(@NotNull @Min(0) Long version, @NotBlank @Size(max = 500) String reason) {}

  public record Policy(
      /** 读取时的并发版本，不允许覆盖其他管理员的更新。 */
      @NotNull @Min(0) Long version,
      /** 关闭或审核注册策略。 */
      @NotNull RegistrationMode registrationMode,
      /** 人工核验依据及操作原因。 */
      @NotBlank @Size(max = 500) String reason) {}
}
