package cn.aiplatform.shared.security;

/** 跨业务模块的统一动作检查入口，仅定义技术契约，不包含角色或资源规则。 权威实现由授权模块提供，业务应用用例依赖此契约以避免与授权模块形成双向模块依赖。 */
public interface ActionGuard {
  /**
   * 检查当前可信主体是否可以执行明确动作；拒绝或依赖不可用必须传播失败。
   *
   * @param code 发行目录中的稳定动作编码，禁止传入用户自定义表达式
   */
  void requireCurrent(String code);
}
