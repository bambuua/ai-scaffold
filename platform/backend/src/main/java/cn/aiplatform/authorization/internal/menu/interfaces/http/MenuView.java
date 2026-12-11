package cn.aiplatform.authorization.internal.menu.interfaces.http;

import cn.aiplatform.authorization.internal.menu.application.MenuService;
import cn.aiplatform.authorization.internal.menu.domain.MenuNode;
import cn.aiplatform.authorization.internal.menu.domain.MenuRules;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 菜单HTTP只读投影，类型/状态以稳定枚举名传输。 */
public record MenuView(
    /** 稳定ID。 */
    String id,
    /** 永久编码。 */
    String code,
    /** 中文名称。 */
    String name,
    /** 节点类型。 */
    String type,
    /** 直属父级，可空。 */
    String parentId,
    /** 页面键，可空。 */
    String pageKey,
    /** 已保存站内路由。 */
    String routePath,
    /** 按钮键，可空。 */
    String actionKey,
    /** 发行权限点说明，不等于授权。 */
    String permissionCode,
    /** 图标。 */
    String iconKey,
    /** 顺序。 */
    int sortOrder,
    /** 显式启停。 */
    String status,
    /** 仅隐藏展示。 */
    boolean hidden,
    /** 管理说明。 */
    String description,
    /** 系统节点保护。 */
    boolean protectedNode,
    /** 乐观版本。 */
    long version,
    /** 更新时间，UTC。 */
    String updatedAt,
    /** 更新主体。 */
    String updatedBy,
    /** 祖先名称，从根到近。 */
    List<String> ancestorPath,
    /** 是否有直属子节点。 */
    boolean hasChildren,
    /** 自身及祖先是否启用。 */
    boolean effectiveEnabled) {
  /**
   * 转换为HTTP投影，树在一次请求内批量读取。
   *
   * @param n 当前节点
   * @param all 有界全部树
   * @return 带路径及有效状态的投影
   */
  public static MenuView of(MenuNode n, List<MenuNode> all) {
    Map<String, MenuNode> index =
        all.stream().collect(Collectors.toMap(MenuNode::id, Function.identity()));
    var ancestors = new java.util.ArrayList<>(MenuService.ancestors(n, all));
    java.util.Collections.reverse(ancestors);
    return new MenuView(
        n.id(),
        n.code(),
        n.name(),
        n.type().name(),
        n.parentId(),
        n.pageKey(),
        n.routePath(),
        n.actionKey(),
        n.permissionCode(),
        n.iconKey(),
        n.sortOrder(),
        n.status().name(),
        n.hidden(),
        n.description(),
        n.protectedNode(),
        n.version(),
        n.updatedAt() == null ? null : n.updatedAt().atOffset(java.time.ZoneOffset.UTC).toString(),
        n.updatedBy(),
        ancestors.stream().map(id -> index.get(id).name()).toList(),
        all.stream().anyMatch(x -> n.id().equals(x.parentId())),
        MenuRules.enabled(n, index));
  }
}
