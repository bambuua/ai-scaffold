package cn.aiplatform.authorization.internal.menu.interfaces.http;

import cn.aiplatform.authorization.contract.AuthorizationPermissions;
import cn.aiplatform.authorization.internal.menu.application.MenuService;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ApiAccess;
import cn.aiplatform.shared.web.PageResult;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 有界发行清单候选；不是数据库管理列表，不接受任意组件名。 */
@RestController
public class MenuCatalogController {
  /** 已发行菜单目录用例。 */
  private final MenuService menus;

  public MenuCatalogController(MenuService menus) {
    this.menus = menus;
  }

  /**
   * 分页浏览固定清单，按钮按父页面筛选。
   *
   * @param type PAGE或BUTTON
   * @param ownerPageKey 父页面键
   * @param keyword 名称或键的关键词
   * @param pageNum 页码
   * @param pageSize 每页上限100
   * @return 发行清单候选，非授权结果
   */
  @GetMapping("/api/v1/menu-page-catalog")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = AuthorizationPermissions.MENU_READ,
      name = "分页浏览固定清单，按钮按父页面筛选。")
  public PageResult<Entry> list(
      @RequestParam(defaultValue = "PAGE") String type,
      @RequestParam(required = false) String ownerPageKey,
      @RequestParam(defaultValue = "") String keyword,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "100") int pageSize) {
    if (pageNum < 1 || pageSize < 1 || pageSize > 100 || !List.of("PAGE", "BUTTON").contains(type))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "候选查询参数无效");
    var entries =
        menus.catalog().stream()
            .flatMap(
                p ->
                    type.equals("PAGE")
                        ? java.util.stream.Stream.of(
                            new Entry(
                                p.pageKey(), p.name(), p.pageKey(), p.permissionCode(), p.path()))
                        : p.actions().stream()
                            .filter(a -> p.pageKey().equals(ownerPageKey))
                            .map(
                                a ->
                                    new Entry(
                                        a.actionKey(),
                                        a.name(),
                                        p.pageKey(),
                                        a.permissionCode(),
                                        p.path())))
            .filter(e -> e.name().contains(keyword) || e.key().contains(keyword))
            .toList();
    long start = (long) (pageNum - 1) * pageSize;
    return new PageResult<>(
        entries.stream().skip(start).limit(pageSize).toList(), entries.size(), pageNum, pageSize);
  }

  /** 固定发行候选的只读字段。 */
  public record Entry(
      /** 页面或动作键。 */
      String key,
      /** 中文名称。 */
      String name,
      /** 所属页面键。 */
      String ownerPageKey,
      /** 权限点说明。 */
      String permissionCode,
      /** 已部署的hash路径。 */
      String path) {}
}
