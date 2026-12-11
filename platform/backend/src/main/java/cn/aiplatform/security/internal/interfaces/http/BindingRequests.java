package cn.aiplatform.security.internal.interfaces.http;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 外部身份绑定请求，发行者只能来自部署可信配置。 */
public final class BindingRequests {
  private BindingRequests() {}

  public record Bind(
      /** 读取时的并发版本，不允许覆盖其他管理员的更新。 */
      @NotNull @Min(0) Long version,
      /** 企业提供方分配的稳定subject，不通过邮箱推断。 */
      @NotBlank @Size(max = 255) String subject,
      /** 人工核验依据及操作原因。 */
      @NotBlank @Size(max = 500) String reason) {}

  public record Revoke(
      /** 读取时的并发版本，不允许覆盖其他管理员的更新。 */
      @NotNull @Min(0) Long version,
      /** 人工核验依据及操作原因。 */
      @NotBlank @Size(max = 500) String reason,
      /** 明确确认撤销最后认证方式导致用户无法登录。 */
      boolean confirmLockout) {}
}
