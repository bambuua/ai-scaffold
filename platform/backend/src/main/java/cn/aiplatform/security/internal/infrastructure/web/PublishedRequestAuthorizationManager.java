package cn.aiplatform.security.internal.infrastructure.web;

import cn.aiplatform.authorization.contract.ActionAuthorization;
import cn.aiplatform.authorization.contract.PermissionCatalog;
import cn.aiplatform.security.internal.interfaces.http.RecentAuthentication;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.security.ActorIdentity;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.http.server.PathContainer;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/** HTTP框架适配：使用Spring路径模板匹配发行清单，未知接口始终拒绝。 */
@Component
public class PublishedRequestAuthorizationManager
    implements AuthorizationManager<RequestAuthorizationContext> {
  /** 唯一业务动作判定。 */
  private final ActionAuthorization actions;

  /** 发行定义，不允许数据库改路由授权。 */
  private final PermissionCatalog catalog;

  /** 精确接口集合权威，与界面节点授权完全独立。 */
  private final cn.aiplatform.authorization.contract.ApiAuthorization apiAuthorization;

  /** 逐条接入的读取范围服务。 */
  private final cn.aiplatform.authorization.contract.ScopedRead scopedRead;

  /** 按框架特异性排序，确保template等静态路径先于{id}。 */
  private volatile List<Route> routes = List.of();

  public PublishedRequestAuthorizationManager(
      ActionAuthorization actions,
      PermissionCatalog catalog,
      cn.aiplatform.authorization.contract.ApiAuthorization apiAuthorization,
      cn.aiplatform.authorization.contract.ScopedRead scopedRead) {
    this.actions = actions;
    this.catalog = catalog;
    this.apiAuthorization = apiAuthorization;
    this.scopedRead = scopedRead;
  }

  /**
   * MVC就绪后构建索引，不在安全配置阶段提前创建控制器。
   *
   * @param event 上下文完成事件
   */
  @org.springframework.context.event.EventListener
  public void initialize(org.springframework.context.event.ContextRefreshedEvent event) {
    routes =
        catalog.bindings().stream()
            .map(b -> new Route(b, new PathPatternParser().parse(b.path())))
            .sorted((a, b) -> PathPattern.SPECIFICITY_COMPARATOR.compare(a.pattern(), b.pattern()))
            .toList();
  }

  @Override
  public AuthorizationDecision authorize(
      Supplier<? extends Authentication> authentication, RequestAuthorizationContext context) {
    var request = context.getRequest();
    String method = request.getMethod().equals("HEAD") ? "GET" : request.getMethod();
    var path =
        PathContainer.parsePath(
            request.getRequestURI().substring(request.getContextPath().length()));
    var route =
        routes.stream()
            .filter(r -> r.binding().method().equals(method) && r.pattern().matches(path))
            .findFirst()
            .orElse(null);
    if (route == null) return new AuthorizationDecision(false);
    if (route.binding().kind().equals(PermissionCatalog.AccessKind.PUBLIC))
      return new AuthorizationDecision(true);
    var auth = authentication.get();
    if (auth == null
        || !auth.isAuthenticated()
        || !(auth.getPrincipal() instanceof ActorIdentity identity))
      return new AuthorizationDecision(false);
    if (route.binding().kind().equals(PermissionCatalog.AccessKind.SELF))
      return new AuthorizationDecision(true);
    var subject = identity.actorSubject();
    String code = route.binding().permissionCode();
    var definition = catalog.permissions().get(code);
    boolean exact = apiAuthorization.allowed(subject, method, route.binding().path());
    boolean allowed = exact && actions.allowed(subject, code);
    if (exact
        && !allowed
        && definition.dataMode()
            == cn.aiplatform.authorization.contract.PermissionDefinition.DataMode.SCOPED) {
      var scope = scopedRead.match(subject, method, route.binding().path());
      if (scope != null) {
        request.setAttribute(
            cn.aiplatform.authorization.contract.ScopedRead.Grant.ATTRIBUTE, scope);
        allowed = true;
      }
    }
    if (!allowed) {
      request.setAttribute(
          "authorizationDenial",
          exact ? actions.denial(subject, code) : cn.aiplatform.shared.error.CommonCode.FORBIDDEN);
      return new AuthorizationDecision(false);
    }
    if (!request.getMethod().equals("GET")
        && !request.getMethod().equals("HEAD")
        && !roleWrite(code)
        && catalog
            .permissions()
            .get(code)
            .risk()
            .equals(cn.aiplatform.authorization.contract.PermissionDefinition.Risk.HIGH)) {
      try {
        RecentAuthentication.require(request);
      } catch (BusinessException e) {
        request.setAttribute("authorizationDenial", e.errorCode());
        return new AuthorizationDecision(false);
      }
    }
    return new AuthorizationDecision(true);
  }

  /** 角色治理以已授操作校验，沿用免二次验密的提交方式。 */
  private static boolean roleWrite(String code) {
    return switch (code) {
      case cn.aiplatform.authorization.contract.AuthorizationPermissions.RBAC_ROLE_CREATE,
              cn.aiplatform.authorization.contract.AuthorizationPermissions.RBAC_ROLE_UPDATE,
              cn.aiplatform.authorization.contract.AuthorizationPermissions.RBAC_ROLE_STATUS,
              cn.aiplatform.authorization.contract.AuthorizationPermissions.RBAC_ROLE_DELETE,
              cn.aiplatform.authorization.contract.AuthorizationPermissions.RBAC_ROLE_PERMISSIONS,
              cn.aiplatform.authorization.contract.AuthorizationPermissions.RBAC_USER_ROLES ->
          true;
      default -> false;
    };
  }

  private record Route(PermissionCatalog.Binding binding, PathPattern pattern) {}
}
