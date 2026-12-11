package cn.aiplatform.authorization.internal.scope.application;

import cn.aiplatform.authorization.contract.ScopedRead;
import cn.aiplatform.authorization.internal.scope.domain.DataScopeRule.ResourceType;
import cn.aiplatform.shared.security.ActorIdentity.Subject;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** 仅批准已逐条接入的读取接口，其余请求沿用原安全边界。 */
@Service
public class ScopedReadService implements ScopedRead {
  static final Map<String, List<ResourceType>> ENDPOINTS =
      Map.of(
          "/api/v1/institutions", List.of(ResourceType.INSTITUTION),
          "/api/v1/institutions/{id}", List.of(ResourceType.INSTITUTION),
          "/api/v1/departments", List.of(ResourceType.DEPARTMENT),
          "/api/v1/departments/{id}", List.of(ResourceType.DEPARTMENT),
          "/api/v1/users", List.of(ResourceType.USER),
          "/api/v1/users/{id}", List.of(ResourceType.USER),
          "/api/v1/organization-exports",
              List.of(ResourceType.INSTITUTION, ResourceType.DEPARTMENT));

  /** 范围与精确接口的同角色关系。 */
  private final ScopeStore store;

  /** 当前账号的权威归属。 */
  private final cn.aiplatform.user.api.UserIdentity users;

  public ScopedReadService(ScopeStore store, cn.aiplatform.user.api.UserIdentity users) {
    this.store = store;
    this.users = users;
  }

  @Override
  public Grant match(Subject subject, String method, String path) {
    if (!"USER".equals(subject.kind()) || !"GET".equals(method)) return null;
    return ENDPOINTS.getOrDefault(path, List.of()).stream()
            .anyMatch(
                type ->
                    store.openFor(subject.userId(), method, path, type)
                        || !store.matching(subject.userId(), method, path, type).isEmpty())
        ? new Grant(subject.userId(), method, path)
        : null;
  }

  @Override
  public List<Rule> current(String type) {
    if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)
        || !(attrs.getRequest().getAttribute(Grant.ATTRIBUTE) instanceof Grant grant)) return null;
    var resource = ResourceType.valueOf(type);
    if (!ENDPOINTS.getOrDefault(grant.path(), List.of()).contains(resource)) return List.of();
    var user = users.byId(grant.userId());
    if (user == null || !user.active() || !user.organizationValid()) return List.of();
    if (store.openFor(grant.userId(), grant.method(), grant.path(), resource))
      return List.of(Rule.OPEN);
    return resolve(store.matching(grant.userId(), grant.method(), grant.path(), resource), user);
  }

  static List<Rule> resolve(
      java.util.Collection<cn.aiplatform.authorization.internal.scope.domain.DataScopeRule> rules,
      cn.aiplatform.user.api.UserIdentity.Snapshot user) {
    return rules.stream()
        .filter(r -> user != null || !r.anchorId().isEmpty())
        .map(
            r ->
                switch (r.scopeKind()) {
                  case SELF -> new Rule("SELF", user.id(), false);
                  case OWN_INSTITUTION ->
                      new Rule("INSTITUTION", user.institutionId(), r.includeDescendants());
                  case OWN_DEPARTMENT ->
                      new Rule("DEPARTMENT", user.departmentId(), r.includeDescendants());
                  default -> new Rule(r.scopeKind().name(), r.anchorId(), r.includeDescendants());
                })
        .filter(r -> r.anchor() != null && !r.anchor().isBlank())
        .toList();
  }
}
