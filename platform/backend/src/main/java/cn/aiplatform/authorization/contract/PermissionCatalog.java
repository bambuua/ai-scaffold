package cn.aiplatform.authorization.contract;

import java.util.List;
import java.util.Map;

/** 只读发行清单契约，应用层不依赖文件读取实现。 */
public interface PermissionCatalog {
  /**
   * 取得发行版本。
   *
   * @return 版本号
   */
  int version();

  /**
   * 获取点定义。
   *
   * @return 不可变编码索引
   */
  Map<String, PermissionDefinition> permissions();

  /**
   * 获取API映射。
   *
   * @return 不可变路由清单
   */
  List<Binding> bindings();

  /** 发行JSON结构。 */
  public record Manifest(
      /** 目录版本。 */
      int version,
      /** 权限点。 */
      List<PermissionDefinition> permissions,
      /** API绑定。 */
      List<Binding> bindings) {}

  /** 单一MVC路由/方法的主要权限点。 */
  public record Binding(
      /** HTTP方法。 */
      String method,
      /** MVC模板路径。 */
      String path,
      /** 权限点，公开/本人接口为空。 */
      String permissionCode,
      /** PUBLIC/SELF/PROTECTED。 */
      AccessKind kind,
      /** 覆盖核对定位。 */
      String handler,
      /** 声明所在接口的中文用途。 */
      String name) {}

  /** 框架入口分类；未知值反序列化失败而不是默认公开。 */
  enum AccessKind {
    PUBLIC,
    SELF,
    PROTECTED
  }
}
