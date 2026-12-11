package cn.aiplatform.authorization.internal.menu.interfaces.http;

import cn.aiplatform.authorization.contract.AuthorizationPermissions;
import cn.aiplatform.authorization.internal.menu.application.MenuInput;
import cn.aiplatform.authorization.internal.menu.application.MenuService;
import cn.aiplatform.authorization.internal.menu.application.MenuStore;
import cn.aiplatform.authorization.internal.menu.domain.MenuStatus;
import cn.aiplatform.authorization.internal.menu.domain.MenuType;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ApiAccess;
import cn.aiplatform.shared.web.PageResult;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 菜单HTTP边界；F04.1阶段由安全配置仅允许引导管理员。 */
@RestController
@RequestMapping("/api/v1/menu-nodes")
public class MenuController {
  /** 菜单事务与查询用例，禁止Controller操作持久化。 */
  private final MenuService menus;

  public MenuController(MenuService menus) {
    this.menus = menus;
  }

  /**
   * 数据库分页，不将祖先补齐行计入total。
   *
   * @param parentId 父级，可空表示根
   * @param searchMode DIRECT或GLOBAL
   * @param keyword 名称或编码关键词
   * @param type 类型，可空
   * @param status 状态，可空
   * @param pageNum 从1开始
   * @param pageSize 每页不超过100
   * @param layout 为真时仅查询目录/页面，计数也排除按钮
   * @return 精确分页
   */
  @GetMapping
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.MENU_READ,
      name = "数据库分页，不将祖先补齐行计入total。")
  public PageResult<MenuView> page(
      @RequestParam(required = false) String parentId,
      @RequestParam(defaultValue = "DIRECT") String searchMode,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) MenuType type,
      @RequestParam(required = false) MenuStatus status,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize,
      @RequestParam(defaultValue = "false") boolean layout) {
    if (!searchMode.equals("DIRECT") && !searchMode.equals("GLOBAL"))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "查询模式无效");
    var p =
        menus.page(
            new MenuStore.Filter(
                parentId,
                searchMode.equals("GLOBAL"),
                keyword,
                type,
                status,
                pageNum,
                pageSize,
                layout));
    var all = menus.all();
    return new PageResult<>(
        p.items().stream().map(n -> MenuView.of(n, all)).toList(),
        p.total(),
        p.pageNum(),
        p.pageSize());
  }

  /**
   * 读取详情及版本。
   *
   * @param id 节点ID
   * @return 详情及ETag
   */
  @GetMapping("/{id}")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.MENU_READ,
      name = "读取详情及版本。")
  public ResponseEntity<MenuView> detail(@PathVariable String id) {
    return response(id);
  }

  /**
   * 查询变更影响，写入时仍需重验。
   *
   * @param id 节点ID
   * @return 影响计数及阶段标记
   */
  @GetMapping("/{id}/impact")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.MENU_READ,
      name = "查询变更影响，写入时仍需重验。")
  public Map<String, Object> impact(@PathVariable String id) {
    return menus.impact(id);
  }

  /**
   * 新建合法节点。
   *
   * @param r 创建字段白名单
   * @return 201及最新版本
   */
  @PostMapping
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.MENU_CREATE,
      name = "新建合法节点。")
  public ResponseEntity<MenuView> create(@Valid @RequestBody MenuRequests.Create r) {
    var n =
        menus.create(
            new MenuInput(
                r.code(),
                r.name(),
                r.type(),
                r.parentId(),
                r.pageKey(),
                r.actionKey(),
                r.iconKey(),
                r.sortOrder(),
                r.status(),
                r.hidden(),
                r.description(),
                r.routePath()));
    return ResponseEntity.status(201)
        .eTag(Long.toString(n.version()))
        .body(MenuView.of(n, menus.all()));
  }

  /**
   * 更新展示字段。
   *
   * @param id 节点ID
   * @param tag If-Match原版本
   * @param r 展示资料
   * @return 最新详情
   */
  @PutMapping("/{id}")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.MENU_UPDATE,
      name = "更新展示字段。")
  public ResponseEntity<MenuView> update(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @Valid @RequestBody MenuRequests.Edit r) {
    menus.update(
        id,
        version(tag),
        r.name(),
        r.iconKey(),
        r.sortOrder(),
        r.hidden(),
        r.description(),
        r.routePath());
    return response(id);
  }

  /**
   * 移动上级。
   *
   * @param id 节点ID
   * @param tag 原版本
   * @param r 新父级及原因
   * @return 最新详情
   */
  @PostMapping("/{id}/move")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.MENU_MOVE,
      name = "移动上级。")
  public ResponseEntity<MenuView> move(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @Valid @RequestBody MenuRequests.Move r) {
    menus.move(id, version(tag), r.parentId(), r.reason());
    return response(id);
  }

  /**
   * 启停节点。
   *
   * @param id 节点ID
   * @param tag 原版本
   * @param r 状态及原因
   * @return 最新详情
   */
  @PostMapping("/{id}/status")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.MENU_STATUS,
      name = "启停节点。")
  public ResponseEntity<MenuView> status(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @Valid @RequestBody MenuRequests.Status r) {
    menus.status(id, version(tag), r.status(), r.reason());
    return response(id);
  }

  /**
   * 有条件逻辑删除。
   *
   * @param id 节点ID
   * @param tag 原版本
   * @param r 原因
   * @return 无响应体
   */
  @PostMapping("/{id}/delete")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.MENU_DELETE,
      name = "有条件逻辑删除。")
  public ResponseEntity<Void> delete(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @Valid @RequestBody MenuRequests.Reason r) {
    menus.delete(id, version(tag), r.reason());
    return ResponseEntity.noContent().build();
  }

  private ResponseEntity<MenuView> response(String id) {
    var n = menus.detail(id);
    return ResponseEntity.ok().eTag(Long.toString(n.version())).body(MenuView.of(n, menus.all()));
  }

  /**
   * 仅接受单个强ETag，不支持通配、弱ETag或客户端覆盖版本。
   *
   * @param tag HTTP版本值
   * @return 正整数版本
   */
  public static long version(String tag) {
    if (tag == null) throw new BusinessException(CommonCode.ETAG_REQUIRED, "请刷新详情后再提交");
    if (!tag.matches("\"[1-9][0-9]{0,17}\""))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "If-Match版本格式无效");
    return Long.parseLong(tag.substring(1, tag.length() - 1));
  }
}
