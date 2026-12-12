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
   * @param rules 新增规则
   * @param removed 待删除的原规则
   * @param actor 当前操作者
   */
  void applyChanges(
      String roleId, List<DataScopeRule> rules, List<DataScopeRule> removed, String actor);

  /**
   * @param type 锚点类型
   * @param ids 去重后的锚点集合
   * @return 是否全部启用
   */
  boolean allActive(String type, Set<String> ids);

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

  /** 按已保存的角色与组键限定可检索对象，不接收任意人员清单。 */
  record MemberFilter(
      /** 规则适用的资源。 */
      DataScopeRule.ResourceType resourceType,
      /** 目标类型，决定使用的目录。 */
      DataScopeRule.ScopeKind scopeKind,
      /** 是否包含下级，属于分组键。 */
      boolean includeDescendants,
      /** 名称、账号或编码关键词。 */
      String keyword,
      /** 限定所属机构。 */
      String institutionId,
      /** 限定所属部门。 */
      String departmentId,
      /** 已在草稿中标记移除的对象。 */
      Set<String> excluded,
      /** 页码，从一开始。 */
      int pageNum,
      /** 当前页容量。 */
      int pageSize,
      /** 原授权版本，防止跨版本混合展示。 */
      long revision) {}

  /** 仅返回范围维护所需的目录摘要。 */
  record Member(
      /** 对象稳定标识。 */
      String id,
      /** 当前视角下的展示名称。 */
      String name,
      /** 业务编码或账号。 */
      String code,
      /** 所属机构或上级机构名称。 */
      String institution,
      /** 所属部门或上级部门名称。 */
      String department,
      /** 来源目录的有效状态。 */
      String status) {}

  /**
   * @param roleId 已校验的角色
   * @param filter 范围分组、筛选与分页
   * @return 已配置目标的当前页
   */
  cn.aiplatform.shared.web.PageResult<Member> members(String roleId, MemberFilter filter);

  /** 预览只返回定位资源所需数据。 */
  record Example(String id, String name) {}
}
