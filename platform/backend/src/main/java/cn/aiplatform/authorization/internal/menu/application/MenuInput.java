package cn.aiplatform.authorization.internal.menu.application;

import cn.aiplatform.authorization.internal.menu.domain.MenuStatus;
import cn.aiplatform.authorization.internal.menu.domain.MenuType;

/** 创建菜单的业务命令，独立于HTTP输入校验。 */
public record MenuInput(
    /** 永久编码。 */
    String code,
    /** 显示名称。 */
    String name,
    /** 节点类型。 */
    MenuType type,
    /** 直属上级，可空。 */
    String parentId,
    /** 页面键，仅页面。 */
    String pageKey,
    /** 动作键，仅按钮。 */
    String actionKey,
    /** 图标键，可空。 */
    String iconKey,
    /** 排序值。 */
    int sortOrder,
    /** 显式状态。 */
    MenuStatus status,
    /** 是否隐藏。 */
    boolean hidden,
    /** 说明，可空。 */
    String description,
    /** 管理员填写的站内路由。 */
    String routePath) {
  /** 兼容仍使用旧页面键的内部调用。 */
  public MenuInput(
      String code,
      String name,
      MenuType type,
      String parentId,
      String pageKey,
      String actionKey,
      String iconKey,
      int sortOrder,
      MenuStatus status,
      boolean hidden,
      String description) {
    this(
        code,
        name,
        type,
        parentId,
        pageKey,
        actionKey,
        iconKey,
        sortOrder,
        status,
        hidden,
        description,
        null);
  }
}
