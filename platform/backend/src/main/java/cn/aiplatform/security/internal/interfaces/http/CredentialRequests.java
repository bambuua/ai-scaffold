package cn.aiplatform.security.internal.interfaces.http;

import cn.aiplatform.security.internal.domain.TicketPurpose;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 凭据HTTP输入，仅声明允许字段，密码不进入toString或审计。 */
public final class CredentialRequests {
  private CredentialRequests() {}

  public record Issue(
      /** 读取时的并发版本，不允许覆盖其他管理员的更新。 */
      @NotNull @Min(0) Long version,
      /** 首次设置或重置密码用途。 */
      @NotNull TicketPurpose purpose,
      /** 人工核验依据及操作原因。 */
      @NotBlank @Size(max = 500) String reason) {}

  public record Consume(
      /** 一次性高熵票据，仅在受控请求内使用，不记录日志。 */
      @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String token,
      /** 原始新密码，不裁剪、不截断。 */
      @NotNull @Size(max = 512) String newPassword,
      /** 用户二次输入的新密码。 */
      @NotNull @Size(max = 512) String confirmPassword) {
    @Override
    public String toString() {
      return "Consume[凭据已隐藏]";
    }
  }

  public record Change(
      /** 当前身份域原始密码，不回显或记录日志。 */
      @NotNull @Size(max = 512) String currentPassword,
      /** 原始新密码，不裁剪、不截断。 */
      @NotNull @Size(max = 512) String newPassword,
      /** 用户二次输入的新密码。 */
      @NotNull @Size(max = 512) String confirmPassword) {
    @Override
    public String toString() {
      return "Change[凭据已隐藏]";
    }
  }

  public record Reauthenticate(@NotNull @Size(max = 512) String currentPassword) {
    @Override
    public String toString() {
      return "Reauthenticate[凭据已隐藏]";
    }
  }
}
