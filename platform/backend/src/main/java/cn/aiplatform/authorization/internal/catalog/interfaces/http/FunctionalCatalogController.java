package cn.aiplatform.authorization.internal.catalog.interfaces.http;

import static cn.aiplatform.authorization.contract.AuthorizationPermissions.MENU_CREATE;
import static cn.aiplatform.authorization.contract.AuthorizationPermissions.MENU_READ;
import static cn.aiplatform.authorization.contract.AuthorizationPermissions.MENU_UPDATE;

import cn.aiplatform.authorization.internal.catalog.application.FunctionalCatalog;
import cn.aiplatform.authorization.internal.menu.application.MenuRegistration;
import cn.aiplatform.authorization.internal.menu.application.MenuService;
import cn.aiplatform.authorization.internal.menu.interfaces.http.MenuController;
import cn.aiplatform.authorization.internal.menu.interfaces.http.MenuView;
import cn.aiplatform.shared.security.ApiAccess;
import cn.aiplatform.shared.web.PageResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 功能/接口只读目录与页面挂载，不允许在浏览器修改接口安全语义。 */
@RestController
public class FunctionalCatalogController {
  /** 制品目录查询和版本核对。 */
  private final FunctionalCatalog catalog;

  /** 页面与发行按钮事务。 */
  private final MenuRegistration registration;

  /** 现有资料/展示版本写入。 */
  private final MenuService menus;

  public FunctionalCatalogController(
      FunctionalCatalog catalog, MenuRegistration registration, MenuService menus) {
    this.catalog = catalog;
    this.registration = registration;
    this.menus = menus;
  }

  /**
   * 查询已发布功能，不会给角色授权。
   *
   * @param module 模块
   * @param keyword 中文关键词
   * @param status 挂载状态
   * @param pageNum 页码
   * @param pageSize 每页条数
   * @return 功能快照分页
   */
  @GetMapping("/api/v1/function-catalog")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = MENU_READ, name = "查询已发布功能，不会给角色授权。")
  public Map<String, Object> functions(
      @RequestParam(required = false) String module,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize) {
    var page = catalog.functions(module, keyword, status, pageNum, pageSize);
    return Map.of(
        "pageDigest",
        catalog.pageDigest(),
        "items",
        page.items(),
        "total",
        page.total(),
        "pageNum",
        pageNum,
        "pageSize",
        pageSize,
        "catalogRevision",
        catalog.revision());
  }

  /**
   * 获取功能及其可追溯操作。
   *
   * @param pageKey 稳定页面键
   * @return 页面和关联接口
   */
  @GetMapping("/api/v1/function-catalog/{pageKey}")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = MENU_READ, name = "获取功能及其可追溯操作。")
  public Map<String, Object> detail(@PathVariable String pageKey) {
    return Map.of(
        "page",
        catalog.pages().stream()
            .filter(p -> p.pageKey().equals(pageKey))
            .findFirst()
            .orElseThrow(
                () ->
                    new cn.aiplatform.shared.error.BusinessException(
                        cn.aiplatform.authorization.internal.menu.domain.MenuError
                            .PAGE_NOT_AVAILABLE,
                        "功能不在当前制品")),
        "catalogRevision",
        catalog.revision());
  }

  /**
   * 读取实际扫描接口，不提供安全规则编辑。
   *
   * @param module 模块
   * @param keyword 路径或中文操作
   * @param method HTTP方法
   * @param accessKind 访问类别
   * @param pageNum 页码
   * @param pageSize 每页条数
   * @return 只读接口分页
   */
  @GetMapping("/api/v1/api-catalog")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = MENU_READ, name = "读取实际扫描接口，不提供安全规则编辑。")
  public PageResult<FunctionalCatalog.ApiRow> apis(
      @RequestParam(required = false) String module,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) String method,
      @RequestParam(required = false) String accessKind,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize) {
    return catalog.apis(module, keyword, method, accessKind, pageNum, pageSize);
  }

  /**
   * 挂载已发布页面及内部按钮，禁止顺带授予角色。
   *
   * @param request 已校验挂载字段
   * @param frontend 浏览器构建摘要
   * @return 新页面
   */
  @PostMapping("/api/v1/menu-nodes/mount-page")
  @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = MENU_CREATE,
      name = "挂载已发布页面及内部按钮，禁止顺带授予角色。")
  public MenuView mount(
      @Valid @RequestBody Mount request,
      @RequestHeader(value = "X-Frontend-Catalog", required = false) String frontend) {
    catalog.checkFrontend(frontend);
    var n =
        registration.mount(
            request.pageKey(),
            request.parentId(),
            request.name(),
            request.iconKey(),
            request.sortOrder(),
            request.hidden(),
            request.reason(),
            request.catalogRevision());
    return MenuView.of(n, menus.all());
  }

  /**
   * 读取页面发行按钮及现有展示状态。
   *
   * @param id 页面ID
   * @return 按钮列表及页面版本
   */
  @GetMapping("/api/v1/menu-nodes/{id}/actions")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = MENU_READ, name = "读取页面发行按钮及现有展示状态。")
  public Map<String, Object> actions(@PathVariable String id) {
    var all = menus.all();
    return Map.of(
        "page",
        MenuView.of(menus.detail(id), all),
        "items",
        all.stream()
            .filter(
                n ->
                    id.equals(n.parentId())
                        && n.type()
                            == cn.aiplatform.authorization.internal.menu.domain.MenuType.BUTTON)
            .map(n -> MenuView.of(n, all))
            .toList());
  }

  /**
   * 查看引用角色，不能在此授予权限。
   *
   * @param id 菜单ID
   * @param pageNum 页码
   * @param pageSize 每页条数
   * @return 数据库引用分页
   */
  @GetMapping("/api/v1/menu-nodes/{id}/roles")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = MENU_READ, name = "查看引用角色，不能在此授予权限。")
  public PageResult<cn.aiplatform.authorization.internal.rbac.domain.Role> references(
      @PathVariable String id,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize) {
    return catalog.references(id, pageNum, pageSize);
  }

  /**
   * 只更改指定页面按钮展示，不改变角色动作。
   *
   * @param id 所属页面
   * @param tag 页面原版本
   * @param request 按钮及原因
   * @return 最新页面/按钮版本
   */
  @PutMapping("/api/v1/menu-nodes/{id}/action-presentation")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = MENU_UPDATE,
      name = "只更改指定页面按钮展示，不改变角色动作。")
  public Map<String, Object> presentation(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @Valid @RequestBody Presentation request) {
    return registration.presentation(
        id, MenuController.version(tag), request.actionKey(), request.hidden(), request.reason());
  }

  /** 挂载白名单，技术身份不得由界面换绑。 */
  public record Mount(
      /** 已发布功能键。 */
      @NotBlank @Size(max = 64) String pageKey,
      /** 父目录，可空。 */
      String parentId,
      /** 显示名。 */
      @NotBlank @Size(max = 64) String name,
      /** 受控图标。 */
      @Size(max = 64) String iconKey,
      /** 排序。 */
      @Min(0) @Max(99999) int sortOrder,
      /** 仅导航隐藏。 */
      boolean hidden,
      /** 原因。 */
      @NotBlank @Size(min = 2, max = 200) String reason,
      /** 当前制品摘要。 */
      @NotBlank @Size(min = 64, max = 64) String catalogRevision) {}

  /** 按钮展示不携带权限编辑字段。 */
  public record Presentation(
      /** 发行动作键。 */
      @NotBlank @Size(max = 96) String actionKey,
      /** 全局隐藏。 */
      boolean hidden,
      /** 修改原因。 */
      @NotBlank @Size(min = 2, max = 200) String reason) {}
}
