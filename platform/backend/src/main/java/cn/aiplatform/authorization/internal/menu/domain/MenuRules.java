package cn.aiplatform.authorization.internal.menu.domain;

import cn.aiplatform.shared.error.BusinessException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** 树业务不变量；必须在结构锁内调用，前端禁选不是安全边界。 */
public final class MenuRules {
  /** 包含按钮在内的最大树深度。 */
  public static final int MAX_DEPTH = 6;

  /** 当前发行导航节点上限，禁止静默截断。 */
  public static final int MAX_NODES = 1000;

  private MenuRules() {}

  /**
   * 验证插入/移动后的整棵树，兼顾被移动节点的全部后代。
   *
   * @param nodes 原树的所有未删除节点
   * @param candidate 拟保存节点
   */
  public static void validateTree(List<MenuNode> nodes, MenuNode candidate) {
    Map<String, MenuNode> all = new HashMap<>();
    nodes.forEach(n -> all.put(n.id(), n));
    all.put(candidate.id(), candidate);
    if (all.size() > MAX_NODES)
      throw new BusinessException(MenuError.MENU_CAPACITY_EXCEEDED, "活动菜单最多1000个");
    if (candidate.type() == MenuType.BUTTON && candidate.parentId() == null) invalid("按钮必须属于页面");
    if (candidate.parentId() != null) {
      var parent = all.get(candidate.parentId());
      if (parent == null) invalid("上级菜单不存在");
      if (candidate.type() == MenuType.BUTTON
          ? parent.type() != MenuType.PAGE
          : parent.type() != MenuType.DIRECTORY) invalid("上级菜单类型不允许");
      var current = parent;
      var visited = new HashSet<String>();
      while (current != null && visited.add(current.id())) {
        if (current.status() != MenuStatus.ENABLED) invalid("不能新增或移动到停用的上级菜单");
        current = all.get(current.parentId());
      }
    }
    for (var node : all.values()) {
      var current = node;
      var visited = new HashSet<String>();
      int depth = 0;
      while (current != null) {
        if (!visited.add(current.id()))
          throw new BusinessException(MenuError.MENU_CYCLE, "不能选择自身或下级作为上级");
        if (++depth > MAX_DEPTH)
          throw new BusinessException(MenuError.MENU_DEPTH_EXCEEDED, "菜单层级最多6层（含按钮）");
        current = all.get(current.parentId());
      }
    }
  }

  /**
   * 判断节点及全部祖先的启用状态。
   *
   * @param node 节点
   * @param all 按ID索引的完整树
   * @return 祖先与自身均启用时为真
   */
  public static boolean enabled(MenuNode node, Map<String, MenuNode> all) {
    var visited = new HashSet<String>();
    var current = node;
    while (current != null) {
      if (!visited.add(current.id()) || current.status() != MenuStatus.ENABLED) return false;
      if (current.parentId() != null && !all.containsKey(current.parentId())) return false;
      current = all.get(current.parentId());
    }
    return true;
  }

  private static void invalid(String message) {
    throw new BusinessException(MenuError.MENU_PARENT_INVALID, message);
  }
}
