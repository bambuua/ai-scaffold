package cn.aiplatform.user.internal.interfaces.http;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** UpdateUserRequest独立输入，未知或越界字段由统一配置拒绝。 */
public record UpdateUserRequest(
    /** 预期版本。 */
    @NotNull @Min(0) Long version,
    /** 显示姓名。 */
    @NotBlank @Size(max = 100) String displayName,
    /** 可空工号。 */
    @Size(max = 64) String employeeNo,
    /** 可空邮箱。 */
    @Email @Size(max = 254) String email,
    /** 可空电话。 */
    @Pattern(regexp = "[+0-9 ()-]*") @Size(max = 32) String phone,
    /** 可空说明。 */
    @Size(max = 500) String description) {}
