package cn.aiplatform.user.api;

import java.util.List;
import java.util.Map;

/** 组织成员查询公开契约；不暴露用户持久化实体。 */
public interface UserMembership {
  /**
   * 当前页直属成员统计，包含所有业务状态。
   *
   * @param kind 机构或部门
   * @param ids 当前页节点ID
   * @return 节点ID到成员数
   */
  Map<String, Long> counts(String kind, List<String> ids);

  /**
   * 判断子树内活跃成员或当前/历史归属引用。
   *
   * @param kind 机构或部门
   * @param id 根节点ID
   * @param historical true查询历史引用，否则仅活跃成员
   * @return 是否需要阻断操作
   */
  boolean referenced(String kind, String id, boolean historical);

  /**
   * 校验负责人候选。
   *
   * @param id 用户ID
   * @return 用户是否启用
   */
  boolean active(String id);
}
