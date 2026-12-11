package cn.aiplatform.security.internal.interfaces.http;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 强退只接受非凭据管理ID，不能由前端上传真实Session ID。 */
public final class SessionRequests {
  private SessionRequests() {}

  public record Force(
      /** 读取时的并发版本，不允许覆盖其他管理员的更新。 */
      @NotNull @Min(0) Long version,
      /** 人工核验依据及操作原因。 */
      @NotBlank @Size(max = 500) String reason,
      /** 明确确认强退包含当前会话。 */
      boolean confirmSelf) {}
}
