package cn.aiplatform.shared.error;

import java.util.Map;

/** 业务异常携带类型化响应码，禁止把所有故障当作冲突。 */
public class BusinessException extends RuntimeException {
  /** 已定义的通用或领域错误枚举。 */
  private final ErrorCode errorCode;

  /** 可安全反馈给调用方的字段级信息，不包含凭据、SQL或堆栈。 */
  private final Map<String, Object> details;

  public BusinessException(ErrorCode code, String message) {
    this(code, message, Map.of());
  }

  public BusinessException(ErrorCode code, String message, Map<String, Object> details) {
    super(message);
    this.errorCode = code;
    this.details = Map.copyOf(details);
  }

  /**
   * 返回稳定响应码枚举，供传输层统一处理。
   *
   * @return 类型化通用或领域错误定义。
   */
  public ErrorCode errorCode() {
    return errorCode;
  }

  /**
   * 返回响应码的稳定字符串，供审计记录和协议序列化。
   *
   * @return 稳定机器响应码，不依赖展示文案。
   */
  public String code() {
    return errorCode.code();
  }

  /**
   * 返回无敏感信息的错误定位信息。
   *
   * @return 可安全反馈的结构化错误信息。
   */
  public Map<String, Object> details() {
    return details;
  }
}
