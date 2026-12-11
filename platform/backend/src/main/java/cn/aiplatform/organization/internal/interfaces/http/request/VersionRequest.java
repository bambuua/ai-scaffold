package cn.aiplatform.organization.internal.interfaces.http.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 状态操作的预期版本和可选原因。 */
public record VersionRequest(
    /** 当前读取的乐观锁版本，必须为正整数。 */
    @NotNull @Min(1) Long version,
    /** 可空操作原因，最多500字，随变更同事务保存到审计。 */
    @Size(max = 500) String reason) {}
