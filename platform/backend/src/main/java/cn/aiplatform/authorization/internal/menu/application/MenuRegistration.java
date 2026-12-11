package cn.aiplatform.authorization.internal.menu.application;

import cn.aiplatform.authorization.internal.catalog.application.FunctionalCatalog;
import cn.aiplatform.authorization.internal.menu.domain.MenuError;
import cn.aiplatform.authorization.internal.menu.domain.MenuNode;
import cn.aiplatform.authorization.internal.menu.domain.MenuRules;
import cn.aiplatform.authorization.internal.menu.domain.MenuStatus;
import cn.aiplatform.authorization.internal.menu.domain.MenuType;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 挂载及发行按钮幂等补齐；不创建角色授权、不覆盖既有展示配置。 */
@Service
public class MenuRegistration {
  /** 菜单事务和显示字段校验。 */
  private final MenuService service;

  /** 结构锁和稳定节点权威。 */
  private final MenuStore store;

  /** 只读制品版本核对。 */
  private final FunctionalCatalog catalog;

  /** 平台唯一审计入口。 */
  private final AuditTrail audit;

  public MenuRegistration(
      MenuService service, MenuStore store, FunctionalCatalog catalog, AuditTrail audit) {
    this.service = service;
    this.store = store;
    this.catalog = catalog;
    this.audit = audit;
  }

  /**
   * 挂载一个实际已发布页面及其按钮，角色保持原集合。
   *
   * @param key 页面稳定键
   * @param parent 直属目录，可空
   * @param name 展示名称
   * @param icon 受控图标
   * @param order 排序
   * @param hidden 导航隐藏
   * @param reason 操作原因
   * @param revision 原发行摘要
   * @return 新页面快照
   */
  @Transactional(rollbackFor = Exception.class)
  public MenuNode mount(
      String key,
      String parent,
      String name,
      String icon,
      int order,
      boolean hidden,
      String reason,
      String revision) {
    catalog.check(revision);
    var p =
        catalog.pages().stream()
            .filter(x -> x.pageKey().equals(key))
            .findFirst()
            .orElseThrow(() -> new BusinessException(MenuError.PAGE_NOT_AVAILABLE, "页面未随当前版本发布"));
    var result =
        service.create(
            new MenuInput(
                "page." + UUID.randomUUID().toString().replace("-", ""),
                name,
                MenuType.PAGE,
                parent,
                key,
                null,
                icon,
                order,
                MenuStatus.ENABLED,
                hidden,
                p.description()));
    audit.record(
        AuditEvent.success(
            "authorization",
            "PAGE_MOUNT",
            "MENU",
            result.id(),
            Map.of("pageKey", key, "reason", reason)));
    return result;
  }

  /**
   * 在页面版本锁下修改其按钮展示，权限集合不变。
   *
   * @param pageId 所属页面
   * @param version 页面原版本
   * @param key 本页面动作键
   * @param hidden 是否隐藏
   * @param reason 变更原因
   * @return 最新页面及按钮
   */
  @Transactional(rollbackFor = Exception.class)
  public Map<String, Object> presentation(
      String pageId, long version, String key, boolean hidden, String reason) {
    store.lock();
    var page = service.detail(pageId);
    if (page.version() != version)
      throw new BusinessException(
          cn.aiplatform.shared.error.CommonCode.ETAG_MISMATCH, "页面已变化，请刷新后重试");
    if (page.type() != MenuType.PAGE)
      throw new BusinessException(MenuError.MENU_PARENT_INVALID, "仅页面具有操作展示");
    var button =
        store.all().stream()
            .filter(n -> pageId.equals(n.parentId()) && key.equals(n.actionKey()))
            .findFirst()
            .orElseThrow(() -> new BusinessException(MenuError.MENU_PARENT_INVALID, "动作不属于当前页面"));
    var updated =
        service.update(
            button.id(),
            button.version(),
            button.name(),
            button.iconKey(),
            button.sortOrder(),
            hidden,
            button.description());
    // 页面版本参与按钮展示并发控制，但不改变页面资料及授权。
    store.update(
        new MenuNode(
            page.id(),
            page.code(),
            page.name(),
            page.type(),
            page.parentId(),
            page.pageKey(),
            page.actionKey(),
            page.permissionCode(),
            page.iconKey(),
            page.sortOrder(),
            page.status(),
            page.hidden(),
            page.description(),
            page.protectedNode(),
            page.version() + 1,
            page.updatedAt(),
            page.updatedBy(),
            page.routePath()),
        version);
    audit.record(
        AuditEvent.success(
            "authorization",
            "BUTTON_PRESENTATION",
            "MENU",
            button.id(),
            Map.of("reason", reason, "hidden", hidden)));
    return Map.of("page", store.find(pageId), "button", updated);
  }

  /** 已验证发行在启动/挂载时补齐按钮；调用方必须通过Spring事务代理。 */
  @Transactional(rollbackFor = Exception.class)
  public void synchronize() {
    store.lock();
    var all = new java.util.ArrayList<>(store.all());
    int added = 0;
    for (var page : List.copyOf(all)) {
      if (page.type() != MenuType.PAGE) continue;
      var definition =
          catalog.pages().stream()
              .filter(p -> p.pageKey().equals(page.pageKey()))
              .findFirst()
              .orElse(null);
      if (definition == null) throw new IllegalStateException("既有页面从制品缺失，须显式退役：" + page.pageKey());
      for (var action : definition.actions()) {
        var old =
            all.stream()
                .filter(n -> action.actionKey().equals(n.actionKey()))
                .findFirst()
                .orElse(null);
        if (old != null) {
          if (!page.id().equals(old.parentId())
              || !action.permissionCode().equals(old.permissionCode()))
            throw new IllegalStateException("按钮身份变更须显式迁移：" + action.actionKey());
          continue;
        }
        String id =
            UUID.nameUUIDFromBytes(
                    ("issued-button:" + action.actionKey())
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .toString();
        var node =
            new MenuNode(
                id,
                "button." + id.replace("-", ""),
                action.name(),
                MenuType.BUTTON,
                page.id(),
                null,
                action.actionKey(),
                action.permissionCode(),
                null,
                0,
                MenuStatus.ENABLED,
                false,
                null,
                false,
                1,
                null,
                "system:catalog");
        // 补齐停用页面的发行节点不代表启用页面；树结构和容量仍需校验。
        MenuRules.validateTree(all.stream().map(n -> enabledForStructure(n)).toList(), node);
        store.insert(node);
        all.add(node);
        added++;
      }
    }
    if (added > 0) {
      store.advance();
      audit.record(
          AuditEvent.success(
              "authorization",
              "CATALOG_BUTTONS_REGISTER",
              "CATALOG",
              catalog.revision(),
              Map.of("added", added)));
    }
  }

  private MenuNode enabledForStructure(MenuNode n) {
    return new MenuNode(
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
        MenuStatus.ENABLED,
        n.hidden(),
        n.description(),
        n.protectedNode(),
        n.version(),
        n.updatedAt(),
        n.updatedBy());
  }
}
