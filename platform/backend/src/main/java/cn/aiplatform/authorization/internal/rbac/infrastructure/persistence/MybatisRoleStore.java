package cn.aiplatform.authorization.internal.rbac.infrastructure.persistence;

import cn.aiplatform.authorization.internal.rbac.application.RoleStore;
import cn.aiplatform.authorization.internal.rbac.domain.RbacError;
import cn.aiplatform.authorization.internal.rbac.domain.Role;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.web.PageResult;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Repository;

/** MyBatis-Plus角色及关系适配，跨模块用户资料通过公开契约查询。 */
@Repository
public class MybatisRoleStore implements RoleStore {
  /** 角色资料持久化。 */
  private final RoleMapper roles;

  /** 当前关联和全局版本。 */
  private final RoleRelationsMapper relations;

  public MybatisRoleStore(RoleMapper roles, RoleRelationsMapper relations) {
    this.roles = roles;
    this.relations = relations;
  }

  @Override
  public void lock() {
    relations.lockState();
  }

  @Override
  public long revision() {
    return relations.revision();
  }

  @Override
  public void advance() {
    relations.advance();
  }

  @Override
  public Role find(String id) {
    return snapshot(
        roles.selectOne(new QueryWrapper<RoleEntity>().eq("id", id).isNull("deleted_at")));
  }

  @Override
  public PageResult<Role> page(
      String keyword, String status, String kind, int pageNum, int pageSize) {
    var q = new QueryWrapper<RoleEntity>().isNull("deleted_at");
    if (keyword != null && !keyword.isBlank()) {
      if (keyword.chars().allMatch(c -> c < 128))
        q.and(w -> w.like("name", keyword).or().like("code", keyword));
      else q.like("name", keyword);
    }
    q.eq(status != null && !status.isEmpty(), "status", status)
        .eq(kind != null && !kind.isEmpty(), "kind", kind)
        .orderByAsc("sort_order", "name", "id");
    var p = roles.selectPage(new Page<RoleEntity>(pageNum, pageSize), q);
    return new PageResult<>(
        p.getRecords().stream().map(this::snapshot).toList(), p.getTotal(), pageNum, pageSize);
  }

  @Override
  public void insert(Role r) {
    try {
      roles.insert(entity(r));
    } catch (org.springframework.dao.DuplicateKeyException e) {
      throw new BusinessException(RbacError.ROLE_CODE_EXISTS, "角色编码已使用且不可复用");
    }
  }

  @Override
  public PageResult<Role> referencing(String menuId, int pageNum, int pageSize) {
    var p = roles.referencing(new Page<RoleEntity>(pageNum, pageSize), menuId);
    return new PageResult<>(
        p.getRecords().stream().map(this::snapshot).toList(), p.getTotal(), pageNum, pageSize);
  }

  @Override
  public void update(Role r, long expected) {
    if (roles.update(
            entity(r),
            new UpdateWrapper<RoleEntity>()
                .eq("id", r.id())
                .eq("version", expected)
                .isNull("deleted_at"))
        != 1) throw new BusinessException(CommonCode.ETAG_MISMATCH, "角色资料已变化，请刷新");
  }

  @Override
  public void delete(String id, long expected) {
    if (roles.update(
            null,
            new UpdateWrapper<RoleEntity>()
                .eq("id", id)
                .eq("version", expected)
                .isNull("deleted_at")
                .set("deleted_at", java.time.LocalDateTime.now(java.time.ZoneOffset.UTC))
                .set("version", expected + 1))
        != 1) throw new BusinessException(CommonCode.ETAG_MISMATCH, "角色资料已变化，请刷新");
    relations.deleteMenus(id);
    relations.deletePermissions(id);
    relations.deleteApis(id);
    relations.deleteDataScopes(id);
    relations.deleteResourceGrants(id);
    relations.deleteOpenScopes(id);
  }

  @Override
  public Set<String> menuIds(String id) {
    return Set.copyOf(relations.menuIds(id));
  }

  @Override
  public Set<String> permissionCodes(String id) {
    return Set.copyOf(relations.permissions(id));
  }

  @Override
  public List<PermissionSource> permissionSources(String userId) {
    return List.copyOf(relations.permissionSources(userId));
  }

  @Override
  public void replacePermissions(String id, Set<String> menus, Set<String> points) {
    var oldMenus = menuIds(id);
    var oldPoints = permissionCodes(id);
    var removedMenus = minus(oldMenus, menus);
    var removedPoints = minus(oldPoints, points);
    var addedMenus = minus(menus, oldMenus);
    var addedPoints = minus(points, oldPoints);
    if (!removedMenus.isEmpty()) relations.removeMenuEntries(id, removedMenus);
    if (!removedPoints.isEmpty()) relations.removePermissionEntries(id, removedPoints);
    if (!addedMenus.isEmpty()) relations.insertMenus(id, addedMenus, actor());
    if (!addedPoints.isEmpty()) relations.insertPermissions(id, addedPoints, actor());
  }

  @Override
  public Set<String> userRoles(String id) {
    return Set.copyOf(relations.userRoles(id));
  }

  @Override
  public void replaceUserRoles(String id, Set<String> values) {
    var old = userRoles(id);
    var removed = minus(old, values);
    var added = minus(values, old);
    if (!removed.isEmpty()) relations.removeUserRoleEntries(id, removed);
    if (!added.isEmpty()) relations.insertUserRoles(id, added, actor());
  }

  @Override
  public Map<String, Long> memberCounts(List<String> ids) {
    return ids.isEmpty()
        ? Map.of()
        : relations.counts(ids).stream()
            .collect(
                Collectors.toMap(
                    RoleRelationsMapper.MemberCount::roleId,
                    RoleRelationsMapper.MemberCount::members));
  }

  @Override
  public PageResult<String> members(String roleId, String userId, int pageNum, int pageSize) {
    var p = relations.members(new Page<String>(pageNum, pageSize), roleId, userId);
    return new PageResult<>(p.getRecords(), p.getTotal(), pageNum, pageSize);
  }

  @Override
  public AccessSnapshot access(String userId) {
    var rows = relations.access(userId);
    return new AccessSnapshot(
        rows.stream()
            .map(RoleRelationsMapper.AccessRow::roleCode)
            .filter(java.util.Objects::nonNull)
            .collect(Collectors.toUnmodifiableSet()),
        rows.stream()
            .map(RoleRelationsMapper.AccessRow::permissionCode)
            .filter(java.util.Objects::nonNull)
            .collect(Collectors.toUnmodifiableSet()),
        rows.getFirst().revision());
  }

  @Override
  public Set<String> visibleMenus(String id) {
    return Set.copyOf(relations.visibleMenus(id));
  }

  @Override
  public Set<String> grantedCodes() {
    return Set.copyOf(relations.grantedCodes());
  }

  private Role snapshot(RoleEntity e) {
    return e == null
        ? null
        : new Role(
            e.getId(),
            e.getCode(),
            e.getName(),
            e.getDescription(),
            e.getKind(),
            e.getStatus(),
            e.getSortOrder(),
            e.getVersion(),
            e.getUpdatedAt());
  }

  private RoleEntity entity(Role r) {
    var e = new RoleEntity();
    e.setId(r.id());
    e.setCode(r.code());
    e.setName(r.name());
    e.setDescription(r.description());
    e.setKind(r.kind());
    e.setStatus(r.status());
    e.setSortOrder(r.sortOrder());
    e.setVersion(r.version());
    e.setCreatedBy(actor());
    e.setUpdatedBy(actor());
    return e;
  }

  private String actor() {
    var a = SecurityContextHolder.getContext().getAuthentication();
    return a == null ? "system" : a.getName();
  }

  private static Set<String> minus(Set<String> a, Set<String> b) {
    return a.stream().filter(x -> !b.contains(x)).collect(Collectors.toSet());
  }

  @Override
  public Map<String, String> joinedTimes(String roleId, List<String> userIds) {
    return userIds.isEmpty()
        ? Map.of()
        : relations.joinedTimes(roleId, userIds).stream()
            .collect(
                Collectors.toMap(
                    RoleRelationsMapper.MembershipTime::userId,
                    r -> r.createdAt().atOffset(java.time.ZoneOffset.UTC).toString()));
  }

  @Override
  public Set<String> existingMembers(String roleId, Set<String> ids) {
    return ids.isEmpty() ? Set.of() : Set.copyOf(relations.existingMembers(roleId, ids));
  }
}
