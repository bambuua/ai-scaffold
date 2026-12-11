package cn.aiplatform.authorization.internal.scope.application;

import cn.aiplatform.authorization.internal.scope.domain.DataScopeRule;
import cn.aiplatform.authorization.internal.scope.domain.DataScopeRule.ResourceType;
import java.util.List;
import java.util.Set;

/** 数据范围持久化端口。 */
public interface ScopeStore {
  /**
   * @param roleId 角色ID
   * @return 显式开放的资源
   */
  Set<ResourceType> openTypes(String roleId);

  /**
   * @param roleId 角色ID
   * @param types 完整开放类型集合
   */
  void replaceOpen(String roleId, Set<ResourceType> types);

  /**
   * @param userId 可信用户ID
   * @param method HTTP方法
   * @param path MVC路径模板
   * @param type 资源类型
   * @return 是否存在同一角色的接口与开放配置
   */
  boolean openFor(String userId, String method, String path, ResourceType type);

  /**
   * @param userId 可信用户ID
   * @param method 已匹配方法
   * @param path MVC模板
   * @param type 资源类型
   * @return 同角色匹配的规则
   */
  List<DataScopeRule> matching(String userId, String method, String path, ResourceType type);

  /**
   * @param roleId 角色ID
   * @return 已配置的完整规则
   */
  List<DataScopeRule> rules(String roleId);

  /**
   * @param roleId 角色ID
   * @param rules 完整规则集合
   * @param actor 当前操作者
   */
  void replace(String roleId, Set<DataScopeRule> rules, String actor);

  /**
   * @param type 锚点类型
   * @param id 锚点ID
   * @return 锚点是否启用
   */
  boolean activeAnchor(String type, String id);

  /**
   * @param type 固定资源类型
   * @param rules 已解析草稿
   * @param pageNum 预览页码
   * @param pageSize 每页数量
   * @return 预览范围内对象名及ID
   */
  cn.aiplatform.shared.web.PageResult<Example> preview(
      ResourceType type,
      List<cn.aiplatform.authorization.contract.ScopedRead.Rule> rules,
      int pageNum,
      int pageSize);

  /** 预览只返回定位资源所需数据。 */
  record Example(String id, String name) {}
}
