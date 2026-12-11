package cn.aiplatform.authorization.internal.menu.domain;

import java.time.LocalDateTime;

/** 菜单权威快照；不持有Web、ORM或角色授权对象。 */
public record MenuNode(
    /** 稳定UUID。 */
    String id,
    /** 永久唯一编码。 */
    String code,
    /** 纯文本显示名。 */
    String name,
    /** 创建后固定类型。 */
    MenuType type,
    /** 直属父节点，根为空。 */
    String parentId,
    /** 页面白名单键，仅PAGE存在。 */
    String pageKey,
    /** 发行动作键，仅BUTTON存在。 */
    String actionKey,
    /** 发行清单关联点，仅描述动作，不是授权结果。 */
    String permissionCode,
    /** 图标白名单键，可空。 */
    String iconKey,
    /** 同级顺序，0至99999。 */
    int sortOrder,
    /** 显式启停。 */
    MenuStatus status,
    /** 仅影响展示，不能替代撤权。 */
    boolean hidden,
    /** 管理说明，可空。 */
    String description,
    /** 保护维护入口的系统节点。 */
    boolean protectedNode,
    /** 乐观版本。 */
    long version,
    /** 更新时间，UTC。 */
    LocalDateTime updatedAt,
    /** 最后更新主体ID。 */
    String updatedBy,
    /** 管理员填写的站内路由。 */
    String routePath) {
  /** 兼容仍使用旧页面键的内部调用。 */
  public MenuNode(
      String id,
      String code,
      String name,
      MenuType type,
      String parentId,
      String pageKey,
      String actionKey,
      String permissionCode,
      String iconKey,
      int sortOrder,
      MenuStatus status,
      boolean hidden,
      String description,
      boolean protectedNode,
      long version,
      LocalDateTime updatedAt,
      String updatedBy) {
    this(
        id,
        code,
        name,
        type,
        parentId,
        pageKey,
        actionKey,
        permissionCode,
        iconKey,
        sortOrder,
        status,
        hidden,
        description,
        protectedNode,
        version,
        updatedAt,
        updatedBy,
        type == MenuType.PAGE && pageKey != null ? "/" + pageKey : null);
  }
}
