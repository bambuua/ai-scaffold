package cn.aiplatform.authorization.contract;

import cn.aiplatform.shared.security.ActorIdentity.Subject;
import java.util.Set;

/** 统一动作授权公开契约；认证适配与内部用例共享，不从菜单显隐推导权限。 */
public interface ActionAuthorization extends cn.aiplatform.shared.security.ActionGuard {
  /**
   * 判断明确注册动作；不抛出正常拒绝异常。
   *
   * @param subject 认证框架提供的可信主体
   * @param code 发行权限编码
   * @return 当前是否允许，包括F05未接入保护
   */
  boolean allowed(Subject subject, String code);

  /**
   * 获取有效明确权限点。
   *
   * @param subject 可信主体
   * @return 当前多角色并集，不代表所有资源可见
   */
  Set<String> permissions(Subject subject);

  /**
   * 获取拒绝原因，不能泄漏目标资源是否存在。
   *
   * @param subject 可信主体
   * @param code 发行点
   * @return 稳定错误码
   */
  cn.aiplatform.shared.error.ErrorCode denial(Subject subject, String code);

  /**
   * 在应用用例入口检查当前可信主体，拒绝异常直接经过公共HTTP错误边界。
   *
   * @param code 发行的稳定动作点
   */
  void requireCurrent(String code);
}
