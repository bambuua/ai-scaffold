package cn.aiplatform.user.internal.interfaces.http;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** EnableUserRequest独立输入，未知或越界字段由统一配置拒绝。 */
public record EnableUserRequest(
    /** 预期版本。 */
    @NotNull @Min(0) Long version) {}
