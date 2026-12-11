package cn.aiplatform.security.internal.application;

import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.security.internal.domain.PlatformIdentity;
import cn.aiplatform.security.internal.domain.PlatformPrincipal;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import org.springframework.security.core.context.SecurityContextHolder;

/** 认证模块已确定的输入与主体检查，不提供任意业务校验框架。 */
public final class AuthChecks {
  private AuthChecks() {}

  /**
   * 当前框架认证主体。
   *
   * @return 最小认证主体
   */
  public static PlatformPrincipal principal() {
    var a = SecurityContextHolder.getContext().getAuthentication();
    if (a == null || !(a.getPrincipal() instanceof PlatformIdentity p))
      throw new BusinessException(CommonCode.UNAUTHENTICATED, "请先登录");
    return p.platform();
  }

  /**
   * 当前稳定审计主体。
   *
   * @return 主体名
   */
  public static String actor() {
    var a = SecurityContextHolder.getContext().getAuthentication();
    return a == null ? "system" : a.getName();
  }

  /**
   * 校验人工原因。
   *
   * @param reason 原因
   * @return 去首尾空白的原因
   */
  public static String reason(String reason) {
    if (reason == null || reason.isBlank() || reason.strip().length() > 500)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "请填写1至500字操作原因");
    return reason.strip();
  }

  /**
   * 统一认证管理版本检查。
   *
   * @param expected 预期版本
   * @param actual 权威版本
   */
  public static void version(long expected, long actual) {
    if (expected < 0 || expected != actual)
      throw new BusinessException(AuthError.AUTH_VERSION_CONFLICT, "认证状态已变化，请刷新后重试");
  }

  /**
   * 列表分页边界。
   *
   * @param number 页码
   * @param size 每页条数
   */
  public static void page(int number, int size) {
    if (number < 1 || size < 1 || size > 100)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "页码须大于0，每页1至100条");
  }
}
