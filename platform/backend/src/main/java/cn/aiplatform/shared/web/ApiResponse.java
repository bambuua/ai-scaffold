package cn.aiplatform.shared.web;

import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.error.ErrorCode;
import java.util.Map;

/** 全局JSON响应契约；文件、流和204使用各自协议，不强行包装。 */
public record ApiResponse<T>(
    /** 稳定响应码，成功为SUCCESS，失败取自通用或领域响应码枚举。 */
    String code,
    /** 面向用户的安全提示，不包含内部栈或SQL。 */
    String message,
    /** 成功的类型化业务数据，失败时为空。 */
    T data,
    /** 从请求入口生成并贯穿日志、响应及审计的追踪标识。 */
    String traceId,
    /** 字段错误或处理建议，禁止包含敏感请求原文。 */
    Map<String, Object> details) {
  /** 构造统一成功响应；业务数据保留原有类型。 */
  public static <T> ApiResponse<T> success(T data, String traceId) {
    return new ApiResponse<>(CommonCode.SUCCESS.code(), "操作成功", data, traceId, Map.of());
  }

  /** 构造统一失败响应，HTTP状态由错误分类单独决定。 */
  public static ApiResponse<Void> failure(
      ErrorCode code, String message, String traceId, Map<String, Object> details) {
    return new ApiResponse<>(code.code(), message, null, traceId, details);
  }
}
