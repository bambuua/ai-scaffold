package cn.aiplatform.authorization.internal.menu.application;

import java.util.List;

/** 当前发行页面清单端口；来源固定文件，不接受客户端组件路径。 */
public interface MenuCatalog {
  /** 页面及其可选择动作。 */
  record PageSpec(
      /** 稳定页面键。 */
      String pageKey,
      /** 页面名称。 */
      String name,
      /** 兼容hash路径。 */
      String path,
      /** 页面读取点。 */
      String permissionCode,
      /** 所属业务模块。 */
      String module,
      /** 面向维护者的用途。 */
      String description,
      /** 已实现动作。 */
      List<ActionSpec> actions) {}

  /** 只能选取实际发行的页面动作。 */
  record ActionSpec(
      /** 稳定动作键。 */
      String actionKey,
      /** 中文动作名。 */
      String name,
      /** 只读动作点。 */
      String permissionCode) {}

  /**
   * 获取当前发行清单。
   *
   * @return 不可修改的清单
   */
  List<PageSpec> pages();

  /**
   * 前后端同制品页面声明摘要。
   *
   * @return SHA-256小写十六进制
   */
  String digest();
}
