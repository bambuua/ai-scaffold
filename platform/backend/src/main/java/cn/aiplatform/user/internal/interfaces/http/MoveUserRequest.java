package cn.aiplatform.user.internal.interfaces.http;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** MoveUserRequest独立输入，未知或越界字段由统一配置拒绝。 */
public record MoveUserRequest(
    /** 预期版本。 */
    @NotNull @Min(0) Long version,
    /** 目标机构。 */
    @NotBlank @Size(max = 36) String institutionId,
    /** 可空目标部门。 */
    @Size(max = 36) String departmentId,
    /** 变更原因。 */
    @NotBlank @Size(max = 500) String reason) {}
