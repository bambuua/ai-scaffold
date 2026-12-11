package cn.aiplatform.shared.observability;

import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;

/** 输出有界异常调用链；不输出异常消息，避免数据库参数、凭据或上传原文泄露。 */
public final class ExceptionDiagnostics {
  /** 最多记录的异常因果层数，防止异常链无限展开。 */
  private static final int MAX_CAUSES = 8;

  /** 每层最多记录的调用帧数，控制单条诊断大小。 */
  private static final int MAX_FRAMES = 40;

  private ExceptionDiagnostics() {}

  /**
   * 保留异常类型和定位调用帧，不读取异常消息或业务对象。
   *
   * @param failure 待定位异常，不可为空
   * @return 有界调用链文本，不含异常消息及SQL参数
   */
  public static String stackTrace(Throwable failure) {
    var result = new StringBuilder();
    var visited = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
    int depth = 0;
    while (failure != null && depth++ < MAX_CAUSES && visited.add(failure)) {
      result.append(failure.getClass().getName()).append('\n');
      Arrays.stream(failure.getStackTrace())
          .limit(MAX_FRAMES)
          .forEach(frame -> result.append("  at ").append(frame).append('\n'));
      failure = failure.getCause();
    }
    if (failure != null) result.append("异常链已截断");
    return result.toString();
  }
}
