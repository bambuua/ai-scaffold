package cn.aiplatform.authorization.internal.catalog.application;

import cn.aiplatform.authorization.contract.PermissionCatalog;
import cn.aiplatform.authorization.contract.PermissionDefinition;
import cn.aiplatform.authorization.internal.menu.application.MenuCatalog;
import cn.aiplatform.authorization.internal.menu.application.MenuStore;
import cn.aiplatform.authorization.internal.menu.domain.MenuError;
import cn.aiplatform.authorization.internal.menu.domain.MenuNode;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.web.PageResult;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 功能与实际接口的只读投影，不建立另一套可编辑权限源。 */
@Service
public class FunctionalCatalog {
  /** 模块发行页面，不含组件路径。 */
  private final MenuCatalog pages;

  /** 实际扫描接口及模块权限。 */
  private final PermissionCatalog permissions;

  /** 菜单权威，仅查询挂载位置和按钮展示。 */
  private final MenuStore menus;

  /** 角色引用权威，不在查询层拼SQL。 */
  private final cn.aiplatform.authorization.internal.rbac.application.RoleStore roles;

  public FunctionalCatalog(
      MenuCatalog pages,
      PermissionCatalog permissions,
      MenuStore menus,
      cn.aiplatform.authorization.internal.rbac.application.RoleStore roles) {
    this.pages = pages;
    this.permissions = permissions;
    this.menus = menus;
    this.roles = roles;
  }

  /**
   * 当前制品语义摘要，和数据库授权版本相互独立。
   *
   * @return 64位小写十六进制摘要
   */
  public String revision() {
    var text =
        pages.pages().stream()
                .sorted(Comparator.comparing(MenuCatalog.PageSpec::pageKey))
                .map(Object::toString)
                .toList()
                .toString()
            + permissions.permissions().values().stream()
                .sorted(Comparator.comparing(PermissionDefinition::code))
                .toList()
            + permissions.bindings();
    try {
      return java.util.HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("JDK缺少SHA-256", e);
    }
  }

  /**
   * 写入前核对草稿使用的发行版本，旧页面不能覆盖新语义。
   *
   * @param expected 草稿发行摘要
   */
  public void check(String expected) {
    if (!revision().equals(expected))
      throw new BusinessException(MenuError.CATALOG_CHANGED, "功能目录已更新，请保留草稿并刷新对照后再提交");
  }

  /**
   * 拒绝前后端模块声明不一致时写入，不能在旧组件上编辑新授权。
   *
   * @param expected 浏览器制品摘要
   */
  public void checkFrontend(String expected) {
    if (!pages.digest().equals(expected))
      throw new BusinessException(MenuError.CATALOG_CHANGED, "页面版本与服务端不一致，请刷新或发布配套前端后重试");
  }

  /**
   * 供客户端在编辑前核对页面版本。
   *
   * @return 发行页面摘要
   */
  public String pageDigest() {
    return pages.digest();
  }

  /**
   * 返回中文功能及真实挂载状态。
   *
   * @param module 模块筛选，可空
   * @param keyword 名称或代码关键字，可空
   * @param status UNMOUNTED或MOUNTED，可空
   * @param pageNum 从1开始
   * @param pageSize 最大100
   * @return 有界制品快照分页，不是数据库分页
   */
  @Transactional(readOnly = true)
  public PageResult<FunctionRow> functions(
      String module, String keyword, String status, int pageNum, int pageSize) {
    var nodes = menus.all();
    var rows =
        pages.pages().stream()
            .map(
                p ->
                    new FunctionRow(
                        p,
                        nodes.stream()
                            .filter(n -> p.pageKey().equals(n.pageKey()))
                            .findFirst()
                            .orElse(null)))
            .filter(r -> module == null || module.isBlank() || module.equals(r.page().module()))
            .filter(r -> match(keyword, r.page().name() + r.page().pageKey()))
            .filter(
                r ->
                    status == null
                        || status.isBlank()
                        || status.equals(r.menu() == null ? "UNMOUNTED" : "MOUNTED"))
            .toList();
    if (status != null && !status.isBlank() && !List.of("UNMOUNTED", "MOUNTED").contains(status))
      bad();
    return page(rows, pageNum, pageSize);
  }

  /**
   * 读取完整有界目录供功能授权使用，不受菜单挂载影响。
   *
   * @return 页面声明
   */
  public List<MenuCatalog.PageSpec> pages() {
    return pages.pages();
  }

  /**
   * 读取接口目录筛选页。
   *
   * @param module 权限模块，可空
   * @param keyword 路径/中文操作，可空
   * @param method HTTP方法，可空
   * @param kind 访问类型，可空
   * @param pageNum 从1开始
   * @param pageSize 最大100
   * @return 不可变扫描快照分页
   */
  public PageResult<ApiRow> apis(
      String module, String keyword, String method, String kind, int pageNum, int pageSize) {
    var rows =
        permissions.bindings().stream()
            .map(
                b ->
                    new ApiRow(
                        b,
                        b.permissionCode() == null
                            ? null
                            : permissions.permissions().get(b.permissionCode())))
            .filter(r -> module == null || module.isBlank() || module.equals(apiModule(r)))
            .filter(r -> method == null || method.isBlank() || method.equals(r.binding().method()))
            .filter(r -> kind == null || kind.isBlank() || kind.equals(r.binding().kind().name()))
            .filter(
                r ->
                    match(
                        keyword,
                        r.binding().path() + (r.operation() == null ? "" : r.operation().name())))
            .toList();
    return page(rows, pageNum, pageSize);
  }

  /**
   * 有界目录分页，溢出页码返回空集合。
   *
   * @param rows 已筛选的不可变目录
   * @param number 页码
   * @param size 每页条数
   * @param <T> 目录行类型
   * @return 快照分页
   */
  public static <T> PageResult<T> page(List<T> rows, int number, int size) {
    if (number < 1 || size < 1 || size > 100) bad();
    long offset = (long) (number - 1) * size;
    int start = (int) Math.min(offset, rows.size());
    return new PageResult<>(
        rows.subList(start, Math.min(start + size, rows.size())), rows.size(), number, size);
  }

  private static boolean match(String keyword, String text) {
    if (keyword != null && keyword.length() > 96) bad();
    return keyword == null
        || text.toLowerCase(java.util.Locale.ROOT)
            .contains(keyword.toLowerCase(java.util.Locale.ROOT));
  }

  private static String apiModule(ApiRow row) {
    if (row.operation() != null)
      return switch (row.operation().module()) {
        case "institution", "department", "organization" -> "organization";
        case "auth" -> "security";
        case "rbac", "menu", "audit" -> "authorization";
        default -> row.operation().module();
      };
    for (String module : List.of("organization", "user", "security", "authorization"))
      if (row.binding().handler().startsWith("cn.aiplatform." + module + ".")) return module;
    return "";
  }

  /**
   * 菜单引用角色的数据库分页。
   *
   * @param menuId 菜单ID
   * @param pageNum 页码
   * @param pageSize 每页条数
   * @return 角色引用
   */
  @Transactional(readOnly = true)
  public PageResult<cn.aiplatform.authorization.internal.rbac.domain.Role> references(
      String menuId, int pageNum, int pageSize) {
    if (pageNum < 1 || pageSize < 1 || pageSize > 100) bad();
    if (menus.find(menuId) == null) throw new BusinessException(MenuError.MENU_NOT_FOUND, "菜单不存在");
    return roles.referencing(menuId, pageNum, pageSize);
  }

  private static void bad() {
    throw new BusinessException(CommonCode.VALIDATION_ERROR, "目录筛选或分页参数无效");
  }

  /** 功能声明及挂载位置。 */
  public record FunctionRow(
      /** 已发布页面。 */
      MenuCatalog.PageSpec page,
      /** 未挂载时为空。 */
      MenuNode menu) {}

  /** 接口映射及可空的业务操作；公开/本人没有角色操作。 */
  public record ApiRow(
      /** 实际映射。 */
      PermissionCatalog.Binding binding,
      /** 业务权限。 */
      PermissionDefinition operation) {}
}
