package cn.aiplatform.authorization.internal.grant.application;

import cn.aiplatform.authorization.contract.ResourceDefinition;
import cn.aiplatform.authorization.contract.ResourcePermission;
import cn.aiplatform.authorization.internal.grant.application.GrantStore.Filter;
import cn.aiplatform.authorization.internal.grant.application.GrantStore.Row;
import cn.aiplatform.authorization.internal.grant.application.GrantStore.Target;
import cn.aiplatform.authorization.internal.rbac.application.AuthorizationActor;
import cn.aiplatform.authorization.internal.rbac.application.RoleStore;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ActionGuard;
import cn.aiplatform.shared.web.PageResult;
import cn.aiplatform.user.api.UserIdentity;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 实例授权只处理直接关系，业务对象的管理资格由所属模块明确检查。 */
@Service
public class InstanceGrants implements ResourcePermission {
  /** 部署时发现，不允许重复或未知编码。 */
  private final Map<String, ResourceDefinition> catalog;

  /** 实例授权持久化。 */
  private final GrantStore store;

  /** 与角色维护共用的授权锁和版本。 */
  private final RoleStore roles;

  /** 当前用户和所属组织的有效性。 */
  private final UserIdentity users;

  /** 角色治理动作校验。 */
  private final ActionGuard guard;

  /** 与授权变更同事务提交的公共审计。 */
  private final AuditTrail audit;

  public InstanceGrants(
      List<ResourceDefinition> definitions,
      GrantStore store,
      RoleStore roles,
      UserIdentity users,
      ActionGuard guard,
      AuditTrail audit) {
    catalog =
        definitions.stream()
            .collect(Collectors.toUnmodifiableMap(ResourceDefinition::code, d -> d));
    for (var d : definitions) {
      if (!d.code().matches("[A-Z][A-Z0-9_]{0,63}")
          || d.name().isBlank()
          || d.actions().isEmpty()
          || d.actions().size() > 20
          || d.actions().entrySet().stream()
              .anyMatch(e -> !e.getKey().matches("[A-Z][A-Z0-9_]{0,47}") || e.getValue().isBlank()))
        throw new IllegalArgumentException("资源类型或动作声明无效：" + d.code());
    }
    this.store = store;
    this.roles = roles;
    this.users = users;
    this.guard = guard;
    this.audit = audit;
  }

  /** 只暴露可展示元数据，不序列化业务实现。 */
  public record Type(String code, String name, Map<String, String> actions) {}

  /** 同一快照内的分页与授权版本。 */
  public record View(
      /** 权限过滤后的关系页。 */
      PageResult<Row> page,
      /** 与当前快照一致的授权版本。 */
      long authRevision) {}

  /**
   * @return 已明确接入的资源类型
   */
  public List<Type> types() {
    guard.requireCurrent("rbac.role.read");
    return catalog.values().stream()
        .map(d -> new Type(d.code(), d.name(), d.actions()))
        .sorted(java.util.Comparator.comparing(Type::code))
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public Set<String> sources(String type, String id, String action, String method, String path) {
    var actor = AuthorizationActor.subject();
    if (type == null
        || id == null
        || id.isBlank()
        || action == null
        || method == null
        || path == null
        || !catalog.containsKey(type)
        || !catalog.get(type).actions().containsKey(action)) return Set.of();
    if ("BOOTSTRAP".equals(actor.kind())) return Set.of("BOOTSTRAP");
    if (!"USER".equals(actor.kind())) return Set.of();
    var user = users.byId(actor.userId());
    if (user == null || !user.active() || !user.organizationValid()) return Set.of();
    return store.sources(new GrantStore.Access(user.id(), type, id, action, method, path));
  }

  /**
   * @param type 资源编码
   * @param keyword 检索关键词
   * @param pageNum 页码
   * @param pageSize 页容量
   * @return 经所属模块过滤的可管理对象
   */
  @Transactional(readOnly = true)
  public PageResult<ResourceDefinition.Option> candidates(
      String type, String keyword, int pageNum, int pageSize) {
    guard.requireCurrent("rbac.role.permissions");
    checkPage(pageNum, pageSize);
    if (keyword.length() > 80) throw invalid();
    return definition(type).candidates(keyword.strip(), pageNum, pageSize);
  }

  /**
   * @param f 固定一侧的查询条件
   * @return 同版本下另一侧的关系清单
   */
  @Transactional(readOnly = true)
  public View read(Filter f) {
    guard.requireCurrent("rbac.role.read");
    checkPage(f.pageNum(), f.pageSize());
    var d = definition(f.type());
    if ((f.roleId() == null) == (f.resourceId() == null)) throw invalid();
    if (f.roleId() != null) {
      if (roles.find(f.roleId()) == null) throw invalid();
      d.grantNames(f.roleId(), Set.of());
    } else d.requireManagement(f.resourceId(), Set.of());
    var page = store.page(f);
    if (f.roleId() != null) {
      var ids = page.items().stream().map(Row::resourceId).collect(Collectors.toSet());
      var names = d.grantNames(f.roleId(), ids);
      if (!names.keySet().containsAll(ids))
        throw new BusinessException(CommonCode.FORBIDDEN, "无权查看完整授权列表");
      var rows =
          page.items().stream()
              .map(
                  r ->
                      new Row(
                          r.resourceId(),
                          r.subjectType(),
                          r.subjectId(),
                          names.get(r.resourceId()),
                          r.actions()))
              .toList();
      page = new PageResult<>(rows, page.total(), f.pageNum(), f.pageSize());
    }
    return new View(page, roles.revision());
  }

  /**
   * 只修改单个对象与主体之间的动作，不覆盖同一角色的其他授权。
   *
   * @param t 目标关系
   * @param desired 期望动作集合，空集合表示撤销
   * @param revision 原授权版本
   * @param reason 变更原因
   * @return 最新版本
   */
  @Transactional(rollbackFor = Exception.class)
  public long save(Target t, Set<String> desired, long revision, String reason) {
    return save(t, desired, revision, reason, false);
  }

  /**
   * @param t 关系键
   * @param desired 期望动作
   * @param revision 授权版本
   * @param reason 原因
   * @param createOnly 新增时禁止覆盖其他页已有关系
   * @return 保存后的版本
   */
  @Transactional(rollbackFor = Exception.class)
  public long save(
      Target t, Set<String> desired, long revision, String reason, boolean createOnly) {
    roles.lock();
    guard.requireCurrent("rbac.role.permissions");
    if (revision != roles.revision())
      throw new BusinessException(CommonCode.ETAG_MISMATCH, "授权已变化，请刷新后重试");
    if (t == null
        || t.subjectType() == null
        || t.subjectId() == null
        || !t.subjectId().matches("[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}")
        || t.resourceId() == null
        || t.resourceId().isBlank()
        || t.resourceId().length() > 128
        || reason == null
        || reason.strip().length() < 2
        || reason.length() > 200
        || desired == null) throw invalid();
    var d = definition(t.type());
    if (desired.stream().anyMatch(a -> a == null || !d.actions().containsKey(a))) throw invalid();
    var before = store.actions(t);
    var added = new TreeSet<>(desired);
    added.removeAll(before);
    var removed = new TreeSet<>(before);
    removed.removeAll(desired);
    var diff = new TreeSet<>(added);
    diff.addAll(removed);
    d.requireManagement(t.resourceId(), Set.copyOf(diff));
    if (createOnly && !before.isEmpty())
      throw new BusinessException(CommonCode.DATA_CONFLICT, "该授权已存在，请在原记录上编辑");
    if (diff.isEmpty()) return revision;
    var actor = AuthorizationActor.subject();
    if (!added.isEmpty()) {
      if (!store.active(t)) throw new BusinessException(CommonCode.VALIDATION_ERROR, "授权主体无效或已停用");
      if (!"BOOTSTRAP".equals(actor.kind())
          && (!"USER".equals(actor.kind()) || store.includes(actor.userId(), t)))
        throw new BusinessException(CommonCode.FORBIDDEN, "不能向本人或本人所属主体追加授权");
    }
    var name =
        org.springframework.security.core.context.SecurityContextHolder.getContext()
            .getAuthentication()
            .getName();
    store.change(t, added, removed, name);
    roles.advance();
    audit.record(
        AuditEvent.success(
            "authorization",
            "RESOURCE_ACCESS_CHANGE",
            t.type(),
            t.resourceId(),
            Map.of(
                "subjectType",
                t.subjectType(),
                "subjectId",
                t.subjectId(),
                "added",
                added,
                "removed",
                removed,
                "reason",
                reason.strip())));
    return roles.revision();
  }

  private ResourceDefinition definition(String type) {
    if (type == null || !catalog.containsKey(type)) throw invalid();
    return catalog.get(type);
  }

  private static void checkPage(int num, int size) {
    if (num < 1 || !Set.of(20, 50, 100).contains(size)) throw invalid();
  }

  private static BusinessException invalid() {
    return new BusinessException(CommonCode.VALIDATION_ERROR, "请检查资源、主体、动作、分页或变更原因");
  }
}
