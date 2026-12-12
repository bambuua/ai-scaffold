package cn.aiplatform.authorization.internal.scope.application;

import cn.aiplatform.authorization.internal.rbac.application.RoleStore;
import cn.aiplatform.authorization.internal.rbac.domain.RoleKind;
import cn.aiplatform.authorization.internal.scope.domain.DataScopeRule;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 角色范围维护，使用既有授权锁和同事务审计。 */
@Service
public class DataScopeCommands {
  /** 范围规则端口。 */
  private final ScopeStore store;

  /** 角色状态与授权版本。 */
  private final RoleStore roles;

  /** 公共审计。 */
  private final AuditTrail audit;

  /** 预览动态归属规则所需的账号快照。 */
  private final cn.aiplatform.user.api.UserIdentity users;

  /** 用权威组织目录批量补充显式锚点名称。 */
  private final cn.aiplatform.organization.api.OrganizationDirectory organizations;

  /** 精确接口登记及角色授予关系。 */
  private final cn.aiplatform.authorization.internal.resource.application.ResourceStore
      apiResources;

  /** 已认证主体的业务动作权限。 */
  private final cn.aiplatform.shared.security.ActionGuard actions;

  public DataScopeCommands(
      ScopeStore store,
      RoleStore roles,
      AuditTrail audit,
      cn.aiplatform.user.api.UserIdentity users,
      cn.aiplatform.organization.api.OrganizationDirectory organizations,
      cn.aiplatform.authorization.internal.resource.application.ResourceStore apiResources,
      cn.aiplatform.shared.security.ActionGuard actions) {
    this.actions = actions;
    this.store = store;
    this.roles = roles;
    this.audit = audit;
    this.users = users;
    this.organizations = organizations;
    this.apiResources = apiResources;
  }

  /**
   * 根据选定样例账号和草稿范围预览对象，不改变角色配置。
   *
   * @param id 角色ID
   * @param type 预览资源类型
   * @param draft 规则草稿
   * @param exampleUserId 样例账号，可空
   * @param pageNum 页码
   * @param pageSize 每页条数
   * @return 当前规则匹配的示例对象页
   */
  @Transactional(readOnly = true)
  public cn.aiplatform.shared.web.PageResult<ScopeStore.Example> preview(
      String id,
      DataScopeRule.ResourceType type,
      Set<DataScopeRule> draft,
      String exampleUserId,
      int pageNum,
      int pageSize) {
    return preview(id, type, draft, exampleUserId, pageNum, pageSize, false);
  }

  /**
   * @param id 角色ID
   * @param type 预览资源
   * @param draft 限定规则草稿
   * @param exampleUserId 可选样例用户
   * @param pageNum 页码
   * @param pageSize 页容量
   * @param open 草稿是否开放本资源
   * @return 样例结果页
   */
  @Transactional(readOnly = true)
  public cn.aiplatform.shared.web.PageResult<ScopeStore.Example> preview(
      String id,
      DataScopeRule.ResourceType type,
      Set<DataScopeRule> draft,
      String exampleUserId,
      int pageNum,
      int pageSize,
      boolean open) {
    actions.requireCurrent("rbac.role.read");
    requireRole(id);
    if (type == null
        || draft == null
        || draft.size() > DataScopeRule.MAX_RULES
        || pageNum < 1
        || pageSize < 1
        || pageSize > 50) throw new BusinessException(CommonCode.VALIDATION_ERROR, "预览范围或分页参数无效");
    if (open)
      return store.preview(
          type,
          List.of(cn.aiplatform.authorization.contract.ScopedRead.Rule.OPEN),
          pageNum,
          pageSize);
    var example = exampleUserId == null ? null : users.byId(exampleUserId);
    if (exampleUserId != null
        && (example == null || !example.active() || !example.organizationValid()))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "请选择当前启用且归属有效的样例账号");
    var selected = draft.stream().filter(rule -> rule.resourceType() == type).toList();
    return store.preview(type, ScopedReadService.resolve(selected, example), pageNum, pageSize);
  }

  /**
   * @param id 角色标识
   * @param filter 已保存的规则维度、版本和筛选条件
   * @return 当前分组明细，版本过期时不混入其他管理员的变更
   */
  @Transactional(readOnly = true)
  public cn.aiplatform.shared.web.PageResult<ScopeStore.Member> members(
      String id, ScopeStore.MemberFilter filter) {
    actions.requireCurrent("rbac.role.read");
    requireRole(id);
    if (filter.revision() != roles.revision())
      throw new BusinessException(CommonCode.ETAG_MISMATCH, "授权已变化，请重新读取");
    if (filter.resourceType() == null
        || filter.scopeKind() == null
        || !Set.of(
                DataScopeRule.ScopeKind.INSTANCE,
                DataScopeRule.ScopeKind.INSTITUTION,
                DataScopeRule.ScopeKind.DEPARTMENT)
            .contains(filter.scopeKind())
        || filter.pageNum() < 1
        || filter.pageNum() > DataScopeRule.MAX_RULES
        || !Set.of(20, 50, 100).contains(filter.pageSize())
        || filter.excluded() == null
        || filter.excluded().size() > DataScopeRule.MAX_RULES
        || filter.keyword() == null
        || filter.keyword().length() > 80)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "分组或分页条件无效");
    return store.members(id, filter);
  }

  /** 角色规则与同一事务内读取的授权版本。 */
  public record View(
      List<DataScopeRule> rules,
      long authRevision,
      Map<String, String> anchorNames,
      Map<String, List<String>> grantedEndpoints,
      Set<DataScopeRule.ResourceType> openTypes,
      Map<DataScopeRule.ResourceType, String> resourceTypes,
      int maxRules) {}

  /**
   * 读取角色的完整策略。
   *
   * @param id 角色ID
   * @return 当前规则和授权版本
   */
  @Transactional(readOnly = true)
  public View read(String id) {
    actions.requireCurrent("rbac.role.read");
    requireRole(id);
    var rules = store.rules(id);
    var names = new java.util.HashMap<String, String>();
    var granted = apiResources.roleApis(id);
    var endpoints = new java.util.HashMap<String, List<String>>();
    for (var type : DataScopeRule.ResourceType.values()) {
      endpoints.put(type.name(), new java.util.ArrayList<>());
    }
    if (!granted.isEmpty()) {
      for (var api : apiResources.all()) {
        if (api.enabled() && api.method().equals("GET") && granted.contains(api.id())) {
          for (var type : ScopedReadService.ENDPOINTS.getOrDefault(api.path(), List.of()))
            endpoints.get(type.name()).add(api.name());
        }
      }
    }
    names.putAll(organizations.names(false, anchors(rules, DataScopeRule.ScopeKind.INSTITUTION)));
    names.putAll(organizations.names(true, anchors(rules, DataScopeRule.ScopeKind.DEPARTMENT)));
    var userIds = List.copyOf(anchors(rules, DataScopeRule.ScopeKind.INSTANCE));
    for (int start = 0; start < userIds.size(); start += 100) {
      users
          .profiles(userIds.subList(start, Math.min(start + 100, userIds.size())))
          .forEach(user -> names.put(user.id(), user.displayName()));
    }
    var resourceTypes =
        new java.util.EnumMap<DataScopeRule.ResourceType, String>(DataScopeRule.ResourceType.class);
    ScopedReadService.ENDPOINTS.values().stream()
        .flatMap(List::stream)
        .forEach(type -> resourceTypes.put(type, type.label()));
    return new View(
        rules,
        roles.revision(),
        names,
        endpoints,
        store.openTypes(id),
        resourceTypes,
        DataScopeRule.MAX_RULES);
  }

  private static Set<String> anchors(List<DataScopeRule> rules, DataScopeRule.ScopeKind kind) {
    return rules.stream()
        .filter(rule -> rule.scopeKind() == kind && !rule.anchorId().isEmpty())
        .map(DataScopeRule::anchorId)
        .collect(java.util.stream.Collectors.toSet());
  }

  /**
   * 替换完整范围配置并审计差异。
   *
   * @param id 自定义角色ID
   * @param revision 读取时的授权版本
   * @param rules 本次完整规则集合
   * @param reason 业务变更原因
   * @return 保存后的授权版本
   */
  @Transactional(rollbackFor = Exception.class)
  public long save(String id, long revision, Set<DataScopeRule> rules, String reason) {
    return save(id, revision, rules, reason, null);
  }

  /**
   * @param id 角色ID
   * @param revision 原授权版本
   * @param rules 限定规则集合
   * @param reason 变更原因
   * @param openTypes 开放的资源类型，空引用表示旧调用保留原配置
   * @return 最新授权版本
   */
  @Transactional(rollbackFor = Exception.class)
  public long save(
      String id,
      long revision,
      Set<DataScopeRule> rules,
      String reason,
      Set<DataScopeRule.ResourceType> openTypes) {
    actions.requireCurrent("rbac.role.permissions");
    roles.lock();
    if (requireRole(id).kind() == RoleKind.BUILTIN)
      throw new BusinessException(CommonCode.FORBIDDEN, "内置角色范围不可修改");
    if (revision != roles.revision())
      throw new BusinessException(CommonCode.ETAG_MISMATCH, "授权已变化，请重新读取");
    if (rules == null
        || rules.size() > DataScopeRule.MAX_RULES
        || reason == null
        || reason.strip().length() < 2
        || reason.length() > 200)
      throw new BusinessException(
          CommonCode.VALIDATION_ERROR, "最多" + DataScopeRule.MAX_RULES + "条规则，变更原因须为2至200字");
    var previous = Set.copyOf(store.rules(id));
    var added = rules.stream().filter(r -> !previous.contains(r)).toList();
    var removed = previous.stream().filter(r -> !rules.contains(r)).toList();
    // 多个资源可以指向同一个锚点，按类别去重后一次校验。
    for (var kind : DataScopeRule.ScopeKind.values()) {
      var ids = anchors(added, kind);
      if (!ids.isEmpty() && !store.allActive(kind.name(), ids))
        throw new BusinessException(CommonCode.VALIDATION_ERROR, "新增规则的目标不存在或未启用");
    }
    var oldOpen = store.openTypes(id);
    var newOpen = openTypes == null ? oldOpen : Set.copyOf(openTypes);
    if (previous.equals(rules) && oldOpen.equals(newOpen)) return revision;
    if (!oldOpen.equals(newOpen)) store.replaceOpen(id, newOpen);
    var authentication =
        org.springframework.security.core.context.SecurityContextHolder.getContext()
            .getAuthentication();
    store.applyChanges(id, added, removed, authentication.getName());
    roles.advance();
    audit.record(
        AuditEvent.success(
            "authorization",
            "ROLE_DATA_SCOPE_CHANGE",
            "ROLE",
            id,
            Map.of(
                "added",
                auditGroups(added),
                "affectedCount",
                added.size()
                    + removed.size()
                    + java.util.stream.Stream.concat(oldOpen.stream(), newOpen.stream())
                        .filter(type -> oldOpen.contains(type) != newOpen.contains(type))
                        .count(),
                "addedCount",
                added.size(),
                "removed",
                auditGroups(removed),
                "removedCount",
                removed.size(),
                "beforeOpen",
                oldOpen,
                "afterOpen",
                newOpen,
                "reason",
                reason.strip())));
    return roles.revision();
  }

  private cn.aiplatform.authorization.internal.rbac.domain.Role requireRole(String id) {
    var role = roles.find(id);
    if (role == null) throw new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "角色不存在");
    return role;
  }

  /**
   * 按完整规则维度归组，保留每个锚点，避免整批替换时重复字段撑满审计摘要。
   *
   * @param changes 单向增删差集
   * @return 资源、规则、级联状态对应的目标集合
   */
  private static Map<String, List<String>> auditGroups(List<DataScopeRule> changes) {
    return changes.stream()
        .sorted(java.util.Comparator.comparing(DataScopeRule::anchorId))
        .collect(
            java.util.stream.Collectors.groupingBy(
                r ->
                    r.resourceType()
                        + "/"
                        + r.scopeKind()
                        + "/"
                        + (r.includeDescendants() ? "含下级" : "本级"),
                java.util.TreeMap::new,
                java.util.stream.Collectors.mapping(
                    DataScopeRule::anchorId, java.util.stream.Collectors.toList())));
  }
}
