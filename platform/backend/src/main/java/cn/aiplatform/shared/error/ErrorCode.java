package cn.aiplatform.shared.error;

/** 通用和领域响应码实现同一契约，禁止使用散落的字符串错误码。 */
public interface ErrorCode {
  /**
   * 返回稳定机器码，发布后不随展示文案变化。
   *
   * @return 稳定机器响应码，不依赖展示文案。
   */
  String code();

  /**
   * 返回错误分类，领域不直接依赖HTTP框架。
   *
   * @return 传输层用于映射状态的错误分类。
   */
  ErrorCategory category();
}
