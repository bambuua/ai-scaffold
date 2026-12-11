package cn.aiplatform.authorization.internal.menu.application;

import cn.aiplatform.authorization.internal.menu.domain.MenuError;
import cn.aiplatform.authorization.internal.menu.domain.MenuNode;
import cn.aiplatform.authorization.internal.menu.domain.MenuRules;
import cn.aiplatform.authorization.internal.menu.domain.MenuStatus;
import cn.aiplatform.authorization.internal.menu.domain.MenuType;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.web.PageResult;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 菜单用例：短事务结构锁、权威树校验与公共审计；不生成角色权限。 */
@Service
public class MenuService {
  /** 菜单存取与结构锁，应用层不访问Mapper。 */
  private final MenuStore store;

  /** 随制品发行的页面/动作目录。 */
  private final MenuCatalog catalog;

  /** 成功同事务，提交后日志由公共审计统一处理。 */
  private final AuditTrail audit;

  /** 当前页面沿用的受控图标，不允许任意组件名。 */
  private static final Set<String> ICONS =
      Set.of("User", "OfficeBuilding", "Menu", "Setting", "Lock", "Monitor", "Folder");

  /** 统一动作权威；内部调用同样经过检查，不把Controller当作唯一授权边界。 */
  private final cn.aiplatform.shared.security.ActionGuard actions;

  public MenuService(
      MenuStore store,
      MenuCatalog catalog,
      AuditTrail audit,
      cn.aiplatform.shared.security.ActionGuard actions) {
    this.actions = actions;
    this.store = store;
    this.catalog = catalog;
    this.audit = audit;
  }

  /**
   * 查询菜单精确分页。
   *
   * @param filter 直属/全局筛选
   * @return 数据库分页
   */
  @Transactional(readOnly = true)
  public PageResult<MenuNode> page(MenuStore.Filter filter) {
    if (filter.pageNum() < 1
        || filter.pageSize() < 1
        || filter.pageSize() > 100
        || filter.keyword() != null && filter.keyword().length() > 64) bad("分页或关键词范围无效");
    return store.page(filter);
  }

  /**
   * 获取未删除菜单。
   *
   * @param id 节点ID
   * @return 最新快照
   */
  @Transactional(readOnly = true)
  public MenuNode detail(String id) {
    var n = store.find(id);
    if (n == null) throw new BusinessException(MenuError.MENU_NOT_FOUND, "菜单不存在或已删除");
    return n;
  }

  /**
   * 查询有界完整树，用于路径/有效状态展示。
   *
   * @return 当前全部未删除菜单
   */
  @Transactional(readOnly = true)
  public List<MenuNode> all() {
    return store.all();
  }

  /**
   * 返回导航变更版本。
   *
   * @return 单调版本
   */
  @Transactional(readOnly = true)
  public long revision() {
    return store.revision();
  }

  /**
   * 查询当前菜单影响，提交时仍需重新校验。
   *
   * @param id 节点ID
   * @return 后代及角色引用计数
   */
  @Transactional(readOnly = true)
  public Map<String, Object> impact(String id) {
    var n = detail(id);
    var all = store.all();
    long descendants =
        all.stream().filter(x -> !x.id().equals(id) && ancestors(x, all).contains(id)).count();
    return Map.of(
        "descendants",
        descendants,
        "roleReferences",
        store.references(id),
        "roleIntegrationReady",
        true,
        "protectedNode",
        n.protectedNode());
  }

  /**
   * 创建节点；异常传播使菜单、版本和审计全部回滚。
   *
   * @param input 已解析的创建命令
   * @return 已保存快照
   */
  @Transactional(rollbackFor = Exception.class)
  public MenuNode create(MenuInput input) {
    actions.requireCurrent("menu.create");
    store.lock();
    var all = store.all();
    String route = input.routePath();
    if (route != null && (input.type() != MenuType.PAGE || input.pageKey() != null))
      bad("仅页面可填写路由，且不能同时提交旧页面键");
    String permission =
        route != null
            ? null
            : validateCatalog(input.type(), input.parentId(), input.pageKey(), input.actionKey());
    if (input.type() == MenuType.PAGE)
      route = checkedRoute(route == null ? "/" + input.pageKey() : route, all, null);
    var n =
        new MenuNode(
            UUID.randomUUID().toString(),
            input.code() == null
                ? "node." + UUID.randomUUID().toString().replace("-", "")
                : input.code(),
            text(input.name(), 64, "名称"),
            input.type(),
            input.parentId(),
            input.pageKey(),
            input.actionKey(),
            permission,
            icon(input.iconKey()),
            order(input.sortOrder()),
            input.status(),
            input.hidden(),
            nullable(input.description(), 500),
            false,
            1,
            null,
            actor(),
            route);
    if (n.code() == null || !n.code().matches("[a-z][a-z0-9._-]{2,63}"))
      bad("菜单编码须为3—64位，以小写英文字母开头");
    if (n.type() == null || n.status() == null) bad("类型和状态必填");
    if (n.type() == MenuType.BUTTON && n.iconKey() != null) bad("按钮不能设置图标");
    MenuRules.validateTree(all, n);
    store.insert(n);
    saved("MENU_CREATE", n, Map.of("code", n.code(), "name", n.name()));
    return store.find(n.id());
  }

  /**
   * 修改显示资料，不改变编码、类型、页面或归属。
   *
   * @param id 节点ID
   * @param version 客户端原版本
   * @param name 显示名
   * @param iconKey 图标键，可空
   * @param sortOrder 同级顺序
   * @param hidden 是否隐藏
   * @param description 说明，可空
   * @return 最新快照
   */
  @Transactional(rollbackFor = Exception.class)
  public MenuNode update(
      String id,
      long version,
      String name,
      String iconKey,
      int sortOrder,
      boolean hidden,
      String description) {
    return update(id, version, name, iconKey, sortOrder, hidden, description, null);
  }

  /**
   * 修改菜单资料和页面地址，保留节点ID与授权引用。
   *
   * @param id 节点ID
   * @param version 原版本
   * @param name 显示名称
   * @param iconKey 图标键
   * @param sortOrder 排序
   * @param hidden 隐藏状态
   * @param description 说明
   * @param routePath 新路由，空值表示不修改
   * @return 最新菜单
   */
  @Transactional(rollbackFor = Exception.class)
  public MenuNode update(
      String id,
      long version,
      String name,
      String iconKey,
      int sortOrder,
      boolean hidden,
      String description,
      String routePath) {
    actions.requireCurrent("menu.update");
    store.lock();
    var old = checked(id, version);
    if (old.protectedNode() && old.hidden() != hidden) protectedNode();
    if (old.type() == MenuType.BUTTON && iconKey != null) bad("按钮不能设置图标");
    var n =
        copy(
            old,
            old.parentId(),
            text(name, 64, "名称"),
            icon(iconKey),
            order(sortOrder),
            old.status(),
            hidden,
            nullable(description, 500));
    if (routePath != null) {
      if (old.type() != MenuType.PAGE) bad("仅页面可维护路由");
      String route = checkedRoute(routePath, store.all(), id);
      if (!Objects.equals(route, old.routePath())) {
        if (old.protectedNode()) protectedNode();
        n =
            new MenuNode(
                n.id(),
                n.code(),
                n.name(),
                n.type(),
                n.parentId(),
                n.pageKey(),
                n.actionKey(),
                n.permissionCode(),
                n.iconKey(),
                n.sortOrder(),
                n.status(),
                n.hidden(),
                n.description(),
                n.protectedNode(),
                n.version(),
                n.updatedAt(),
                n.updatedBy(),
                route);
      }
    }
    store.update(n, version);
    saved("MENU_UPDATE", n, Map.of("before", old, "after", n));
    return store.find(id);
  }

  /**
   * 移动节点并重验全子树及动作归属。
   *
   * @param id 节点ID
   * @param version 原版本
   * @param parentId 新父级，可空
   * @param reason 调整原因
   * @return 最新快照
   */
  @Transactional(rollbackFor = Exception.class)
  public MenuNode move(String id, long version, String parentId, String reason) {
    actions.requireCurrent("menu.move");
    store.lock();
    var old = checked(id, version);
    reason = reason(reason);
    if (old.protectedNode()) protectedNode();
    if (Objects.equals(old.parentId(), parentId)) return old;
    if (old.type() != MenuType.PAGE)
      validateCatalog(old.type(), parentId, old.pageKey(), old.actionKey());
    var n =
        copy(
            old,
            parentId,
            old.name(),
            old.iconKey(),
            old.sortOrder(),
            old.status(),
            old.hidden(),
            old.description());
    MenuRules.validateTree(store.all(), n);
    store.update(n, version);
    saved(
        "MENU_MOVE",
        n,
        Map.of(
            "beforeParent",
            Objects.toString(old.parentId(), "ROOT"),
            "afterParent",
            Objects.toString(parentId, "ROOT"),
            "reason",
            reason));
    return store.find(id);
  }

  /**
   * 改变显式启停，不覆盖后代原状态。
   *
   * @param id 节点ID
   * @param version 原版本
   * @param status 新状态
   * @param reason 调整原因
   * @return 最新快照
   */
  @Transactional(rollbackFor = Exception.class)
  public MenuNode status(String id, long version, MenuStatus status, String reason) {
    actions.requireCurrent("menu.status");
    store.lock();
    var old = checked(id, version);
    reason = reason(reason);
    if (old.protectedNode()) protectedNode();
    if (status == null) bad("状态必填");
    if (old.status() == status) return old;
    var n =
        copy(
            old,
            old.parentId(),
            old.name(),
            old.iconKey(),
            old.sortOrder(),
            status,
            old.hidden(),
            old.description());
    store.update(n, version);
    saved(
        status == MenuStatus.ENABLED ? "MENU_ENABLE" : "MENU_DISABLE",
        n,
        Map.of("reason", reason, "before", old.status(), "after", status));
    return store.find(id);
  }

  /**
   * 删除已停用且无子节点、无角色引用的节点。
   *
   * @param id 节点ID
   * @param version 原版本
   * @param reason 删除原因
   */
  @Transactional(rollbackFor = Exception.class)
  public void delete(String id, long version, String reason) {
    actions.requireCurrent("menu.delete");
    store.lock();
    var old = checked(id, version);
    reason = reason(reason);
    if (old.protectedNode() || old.type() == MenuType.PAGE) protectedNode();
    if (old.status() != MenuStatus.DISABLED)
      throw new BusinessException(MenuError.MENU_NOT_DISABLED, "请先停用菜单");
    if (store.all().stream().anyMatch(n -> id.equals(n.parentId())))
      throw new BusinessException(MenuError.MENU_HAS_CHILDREN, "请先处理所有下级菜单");
    if (store.references(id) > 0)
      throw new BusinessException(MenuError.MENU_REFERENCED, "菜单仍被角色引用，请先撤销授权");
    store.delete(id, version);
    saved("MENU_DELETE", old, Map.of("reason", reason, "code", old.code()));
  }

  /**
   * 读取只读发行目录。
   *
   * @return 页面及其真实动作
   */
  public List<MenuCatalog.PageSpec> catalog() {
    return catalog.pages();
  }

  /**
   * 获取祖先ID，防止损坏数据导致无限循环。
   *
   * @param n 当前节点
   * @param nodes 完整树
   * @return 从近到远的祖先ID
   */
  public static List<String> ancestors(MenuNode n, List<MenuNode> nodes) {
    var index = nodes.stream().collect(Collectors.toMap(MenuNode::id, Function.identity()));
    var result = new java.util.ArrayList<String>();
    String id = n.parentId();
    while (id != null && !result.contains(id)) {
      result.add(id);
      var parent = index.get(id);
      id = parent == null ? null : parent.parentId();
    }
    return List.copyOf(result);
  }

  private MenuNode checked(String id, long version) {
    var n = detail(id);
    if (n.version() != version)
      throw new BusinessException(CommonCode.ETAG_MISMATCH, "菜单已变化，请刷新后重试");
    return n;
  }

  private String validateCatalog(MenuType type, String parent, String page, String action) {
    if (type == null) bad("类型必填");
    if (type == MenuType.PAGE) {
      if (action != null) bad("页面不能设置按钮动作");
      return catalog.pages().stream()
          .filter(p -> p.pageKey().equals(page))
          .findFirst()
          .orElseThrow(() -> new BusinessException(MenuError.MENU_PARENT_INVALID, "页面未随当前版本部署"))
          .permissionCode();
    }
    if (page != null) bad("只有页面允许设置页面键");
    if (type == MenuType.BUTTON) {
      var owner = detail(parent);
      if (owner.type() != MenuType.PAGE) bad("按钮必须属于页面");
      if (action == null || !action.matches("[a-z][a-z0-9._-]{2,95}"))
        bad("按钮标识须为3—96位小写字母、数字、点、下划线或短横线，以字母开头");
      return catalog.pages().stream()
          .filter(p -> p.pageKey().equals(owner.pageKey()))
          .flatMap(p -> p.actions().stream())
          .filter(a -> a.actionKey().equals(action))
          .map(MenuCatalog.ActionSpec::permissionCode)
          .findFirst()
          .orElse(null);
    }
    if (action != null) bad("目录不能设置按钮动作");
    return null;
  }

  private MenuNode copy(
      MenuNode n,
      String parent,
      String name,
      String icon,
      int order,
      MenuStatus status,
      boolean hidden,
      String description) {
    return new MenuNode(
        n.id(),
        n.code(),
        name,
        n.type(),
        parent,
        n.pageKey(),
        n.actionKey(),
        n.permissionCode(),
        icon,
        order,
        status,
        hidden,
        description,
        n.protectedNode(),
        n.version() + 1,
        n.updatedAt(),
        actor(),
        n.routePath());
  }

  private void saved(String action, MenuNode n, Map<String, Object> detail) {
    store.advance();
    audit.record(AuditEvent.success("authorization", action, "MENU", n.id(), detail));
  }

  private static String actor() {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    return auth == null ? "system" : auth.getName();
  }

  private static String text(String s, int max, String name) {
    if (s == null || s.isBlank() || s.strip().length() > max) bad(name + "不能为空或超过" + max + "字符");
    return s.strip();
  }

  private static String nullable(String s, int max) {
    if (s == null) return null;
    if (s.length() > max) bad("说明超出长度限制");
    return s.strip();
  }

  private static String reason(String s) {
    String value = text(s, 200, "原因");
    if (value.length() < 2) bad("原因至少2个字符");
    return value;
  }

  private static int order(int n) {
    if (n < 0 || n > 99999) bad("排序须为0—99999");
    return n;
  }

  private static String icon(String value) {
    if (value != null && !ICONS.contains(value)) bad("请选择已注册图标");
    return value;
  }

  private static void protectedNode() {
    throw new BusinessException(MenuError.MENU_PROTECTED, "系统维护入口受保护，不能修改此项");
  }

  private static String checkedRoute(String raw, List<MenuNode> nodes, String id) {
    String route = raw.strip();
    if (route.length() > 128
        || !route.matches("(/[a-z0-9_-]+)+")
        || Set.of("/account", "/set-password", "/login", "/register").contains(route)
        || route.equals("/api")
        || route.startsWith("/api/")
        || route.equals("/actuator")
        || route.startsWith("/actuator/")) bad("请输入有效的站内页面路径，例如 /users");
    if (nodes.stream().anyMatch(n -> route.equals(n.routePath()) && !n.id().equals(id)))
      throw new BusinessException(MenuError.PAGE_ALREADY_BOUND, "该路由已绑定其他页面");
    return route;
  }

  private static void bad(String message) {
    throw new BusinessException(CommonCode.VALIDATION_ERROR, message);
  }
}
