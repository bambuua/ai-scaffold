package cn.aiplatform.authorization.internal.catalog.infrastructure;

import cn.aiplatform.authorization.contract.PermissionCatalog;
import cn.aiplatform.authorization.internal.rbac.application.RoleStore;
import java.util.HashSet;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** 发布/启动门禁：所有业务MVC接口必须有显式登记，未知权限引用拒绝就绪。 */
@Component
public class PermissionCoverageVerifier {
  /** 只读发行目录。 */
  private final PermissionCatalog catalog;

  /** 权威关联检查，不能静默抹掉发行删除的权限。 */
  private final RoleStore roles;

  public PermissionCoverageVerifier(PermissionCatalog catalog, RoleStore roles) {
    this.catalog = catalog;
    this.roles = roles;
  }

  /**
   * 对照实际MVC映射，不将清单存在当作接口覆盖已通过。
   *
   * @param event Spring完成上下文初始化事件
   */
  @EventListener
  public void verify(ContextRefreshedEvent event) {
    var mapping =
        event
            .getApplicationContext()
            .getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class);
    var published = new HashSet<String>();
    catalog.bindings().forEach(b -> published.add(b.method() + " " + b.path()));
    var actual = new HashSet<String>();
    mapping
        .getHandlerMethods()
        .forEach(
            (info, method) ->
                info.getPatternValues().stream()
                    .filter(p -> p.startsWith("/api/"))
                    .forEach(
                        path ->
                            info.getMethodsCondition()
                                .getMethods()
                                .forEach(m -> actual.add(m.name() + " " + path))));
    if (!published.equals(actual)) {
      var missing = new HashSet<>(actual);
      missing.removeAll(published);
      var stale = new HashSet<>(published);
      stale.removeAll(actual);
      throw new IllegalStateException("接口权限目录覆盖不一致，缺失=" + missing + "，过时=" + stale);
    }
    var unknown = new HashSet<>(roles.grantedCodes());
    unknown.removeAll(catalog.permissions().keySet());
    if (!unknown.isEmpty()) throw new IllegalStateException("角色引用了当前发行未登记权限：" + unknown);
  }
}
