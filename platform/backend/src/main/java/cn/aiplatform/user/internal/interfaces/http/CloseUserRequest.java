package cn.aiplatform.user.internal.interfaces.http;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** CloseUserRequest独立输入，未知或越界字段由统一配置拒绝。 */
public record CloseUserRequest(
    /** 预期版本。 */
    @NotNull @Min(0) Long version,
    /** 注销原因。 */
    @NotBlank @Size(max = 500) String reason,
    /** 二次确认账号。 */
    @NotBlank @Size(max = 64) String confirmUsername) {}
