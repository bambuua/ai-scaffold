package cn.aiplatform.authorization.internal.menu.interfaces.http;

import cn.aiplatform.authorization.internal.menu.application.MenuService;
import cn.aiplatform.authorization.internal.menu.domain.MenuNode;
import cn.aiplatform.authorization.internal.menu.domain.MenuRules;
import cn.aiplatform.authorization.internal.menu.domain.MenuType;
import cn.aiplatform.shared.security.ApiAccess;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 当前用户导航；F04.1阶段仅引导域可见管理导航，固定个人入口由壳层保留。 */
@RestController
public class NavigationController {
  /** 菜单查询及发行目录，不访问Mapper或原始会话。 */
  private final MenuService menus;

  /** 统一动作权威，导航只用于展示。 */
  private final cn.aiplatform.authorization.contract.ActionAuthorization actions;

  /** 明确角色菜单关系，不自动授予所有子节点。 */
  private final cn.aiplatform.authorization.internal.rbac.application.RoleStore roles;

  public NavigationController(
      MenuService menus,
      cn.aiplatform.authorization.contract.ActionAuthorization actions,
      cn.aiplatform.authorization.internal.rbac.application.RoleStore roles) {
    this.menus = menus;
    this.actions = actions;
    this.roles = roles;
  }

  /**
   * 获取当前主体的有效导航，不把按钮展示当作接口授权。
   *
   * @return 有界导航、按钮与版本
   */
  @GetMapping("/api/v1/me/navigation")
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "获取当前主体的有效导航，不把按钮展示当作接口授权。")
  public Navigation navigation() {
    var subject =
        cn.aiplatform.authorization.internal.rbac.application.AuthorizationActor.subject();
    boolean bootstrap = subject.kind().equals("BOOTSTRAP");
    var all = menus.all();
    var index = all.stream().collect(Collectors.toMap(MenuNode::id, Function.identity()));
    var ids =
        bootstrap
            ? all.stream().map(MenuNode::id).collect(Collectors.toSet())
            : roles.visibleMenus(subject.userId());
    var visible =
        all.stream()
            .filter(n -> ids.contains(n.id()) && n.type() != MenuType.DIRECTORY)
            .filter(
                n ->
                    MenuRules.enabled(n, index)
                        && !n.hidden()
                        && MenuService.ancestors(n, all).stream()
                            .noneMatch(id -> index.get(id).hidden()))
            .toList();
    var pages = visible.stream().filter(n -> n.type() == MenuType.PAGE).toList();
    var included = pages.stream().map(MenuNode::id).collect(Collectors.toSet());
    pages.forEach(n -> included.addAll(MenuService.ancestors(n, all)));
    var nodes = all.stream().filter(n -> included.contains(n.id())).toList();
    return new Navigation(
        tree(null, nodes),
        visible.stream().filter(n -> n.type() == MenuType.BUTTON).map(MenuNode::actionKey).toList(),
        menus.revision());
  }

  private List<NavNode> tree(String parent, List<MenuNode> nodes) {
    return nodes.stream()
        .filter(n -> java.util.Objects.equals(parent, n.parentId()) && n.type() != MenuType.BUTTON)
        .map(
            n ->
                new NavNode(
                    n.id(),
                    n.name(),
                    n.pageKey(),
                    n.routePath() == null ? null : "#" + n.routePath().substring(1),
                    n.iconKey(),
                    tree(n.id(), nodes)))
        .toList();
  }

  /** 当前导航版本与实际可见项，不含真实会话标识。 */
  public record Navigation(
      /** 按层级排列的导航。 */
      List<NavNode> items,
      /** 当前可显示动作键，不是API授权凭证。 */
      List<String> buttons,
      /** 菜单版本。 */
      long menuRevision) {}

  /** 受控导航，不包含组件源码路径。 */
  public record NavNode(
      /** 节点ID。 */
      String id,
      /** 显示名称。 */
      String name,
      /** 页面白名单键，目录为空。 */
      String pageKey,
      /** 已有hash路径，目录为空。 */
      String path,
      /** 受控图标键，可空；前端只映射静态白名单。 */
      String iconKey,
      /** 直属可见子节点。 */
      List<NavNode> children) {}
}
