package cn.aiplatform.authorization.contract;

import cn.aiplatform.shared.web.PageResult;
import java.util.Map;
import java.util.Set;

/** 由真实业务提供的实例授权入口。实现必须按当前身份过滤候选并检查生命周期。 */
public interface ResourceDefinition {
  /**
   * @return 部署后不可复用的稳定类型编码
   */
  String code();

  /**
   * @return 业务中文名称
   */
  String name();

  /**
   * @return 动作编码及中文名称，未声明的动作不可授予
   */
  Map<String, String> actions();

  /** 可授权业务对象的最小展示信息。 */
  record Option(String id, String name) {}

  /**
   * 角色侧选择器，仅返回当前管理员可管理对象。
   *
   * @param keyword 名称或编码
   * @param pageNum 页码
   * @param pageSize 页容量
   * @return 已按权限过滤的数据库页
   */
  PageResult<Option> candidates(String keyword, int pageNum, int pageSize);

  /**
   * 在查询与变更时检查业务对象存在性、可管理性和转授边界；失败必须抛异常。
   *
   * @param resourceId 对象主键
   * @param changes 变更的动作集合，空集表示读取授权
   */
  void requireManagement(String resourceId, Set<String> changes);

  /**
   * 批量提供角色已配置对象名称，无法完整查看时拒绝整个跨对象视图。
   *
   * @param roleId 角色标识
   * @param ids 当前页对象标识，空集合仍需验证角色视图访问权
   * @return 有权查看的名称
   */
  Map<String, String> grantNames(String roleId, Set<String> ids);
}
