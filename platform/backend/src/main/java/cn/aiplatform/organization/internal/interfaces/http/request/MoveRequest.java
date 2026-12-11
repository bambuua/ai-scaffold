package cn.aiplatform.organization.internal.interfaces.http.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** 目标上级为空表示根节点；版本为用户实际读取值。 */
public record MoveRequest(@NotNull @Min(1) Long version, String parentId) {}
