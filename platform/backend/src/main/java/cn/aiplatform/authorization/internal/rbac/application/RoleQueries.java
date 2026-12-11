package cn.aiplatform.authorization.internal.rbac.application;

import cn.aiplatform.authorization.internal.rbac.domain.RbacError;
import cn.aiplatform.authorization.internal.rbac.domain.Role;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.web.PageResult;
import cn.aiplatform.user.api.UserIdentity;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 角色只读投影与成员数据库分页，不在分页后按用户资料过滤。 */
@Service
@Transactional(readOnly = true)
public class RoleQueries {
  /** 角色及关系权威查询。 */
  private final RoleStore roles;

  /** 用户公开身份和有界资料投影。 */
  private final UserIdentity users;

  /** 当前页批量组织名称，避免暴露难以理解的机构ID和逐成员查询。 */
  private final cn.aiplatform.organization.api.OrganizationDirectory organizations;

  public RoleQueries(
      RoleStore roles,
      UserIdentity users,
      cn.aiplatform.organization.api.OrganizationDirectory organizations) {
    this.roles = roles;
    this.users = users;
    this.organizations = organizations;
  }

  /**
   * 分页角色并批量补充成员数量。
   *
   * @param keyword 可空关键词
   * @param status 可空启停
   * @param kind 可空类型
   * @param pageNum 页码
   * @param pageSize 最大100
   * @return 当前页资料
   */
  public PageResult<RoleRow> page(
      String keyword, String status, String kind, int pageNum, int pageSize) {
    pageRange(pageNum, pageSize);
    if (keyword != null && keyword.length() > 64
        || status != null && !List.of("ENABLED", "DISABLED", "").contains(status)
        || kind != null && !List.of("CUSTOM", "BUILTIN", "").contains(kind)) bad();
    var p = roles.page(keyword, status, kind, pageNum, pageSize);
    var counts = roles.memberCounts(p.items().stream().map(Role::id).toList());
    return new PageResult<>(
        p.items().stream().map(r -> new RoleRow(r, counts.getOrDefault(r.id(), 0L))).toList(),
        p.total(),
        pageNum,
        pageSize);
  }

  /**
   * 角色详情。
   *
   * @param id 角色ID
   * @return 未删除快照
   */
  public Role detail(String id) {
    var r = roles.find(id);
    if (r == null) throw new BusinessException(RbacError.ROLE_NOT_FOUND, "角色不存在或已删除");
    return r;
  }

  /**
   * 完整授权集合供差异编辑。
   *
   * @param id 角色ID
   * @return 关系集合和统一版本
   */
  public GrantView permissions(String id) {
    detail(id);
    return new GrantView(roles.menuIds(id), roles.permissionCodes(id), roles.revision());
  }

  /**
   * 当前用户角色集合，与资料版本分离。
   *
   * @param userId 普通用户ID
   * @return 已存在角色和授权版本
   */
  public UserRoleView userRoles(String userId) {
    if (users.byId(userId) == null)
      throw new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "用户不存在");
    return new UserRoleView(
        roles.userRoles(userId).stream()
            .map(roles::find)
            .filter(java.util.Objects::nonNull)
            .toList(),
        roles.revision());
  }

  /**
   * 成员精确账号定位，先分页关系再批量回显资料。
   *
   * @param roleId 角色ID
   * @param username 可空精确账号
   * @param pageNum 页码
   * @param pageSize 最大100
   * @return 精确关联分页及原授权版本
   */
  public MemberPage members(String roleId, String username, int pageNum, int pageSize) {
    pageRange(pageNum, pageSize);
    detail(roleId);
    String userId = null;
    if (username != null && !username.isBlank()) {
      var user = users.byUsername(username.strip().toLowerCase(java.util.Locale.ROOT));
      if (user == null)
        return new MemberPage(new PageResult<>(List.of(), 0, pageNum, pageSize), roles.revision());
      userId = user.id();
    }
    var p = roles.members(roleId, userId, pageNum, pageSize);
    var profiles =
        users.profiles(p.items()).stream()
            .collect(java.util.stream.Collectors.toMap(UserIdentity.Profile::id, x -> x));
    var institutionNames =
        organizations.names(
            false,
            profiles.values().stream()
                .map(UserIdentity.Profile::institutionId)
                .collect(java.util.stream.Collectors.toSet()));
    var departmentNames =
        organizations.names(
            true,
            profiles.values().stream()
                .map(UserIdentity.Profile::departmentId)
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet()));
    var joined = roles.joinedTimes(roleId, p.items());
    return new MemberPage(
        new PageResult<>(
            p.items().stream()
                .map(
                    id -> {
                      var profile = profiles.get(id);
                      return new Member(
                          id,
                          profile,
                          profile == null ? null : institutionNames.get(profile.institutionId()),
                          profile == null || profile.departmentId() == null
                              ? null
                              : departmentNames.get(profile.departmentId()),
                          joined.get(id));
                    })
                .toList(),
            p.total(),
            p.pageNum(),
            p.pageSize()),
        roles.revision());
  }

  /**
   * 当前授权版本供本人页面刷新。
   *
   * @return 权威版本
   */
  public long revision() {
    return roles.revision();
  }

  /**
   * 返回当前成员数，供启停恢复影响确认，不能使用占位零值。
   *
   * @param roleId 角色ID
   * @return 当前关联人数
   */
  public long memberCount(String roleId) {
    detail(roleId);
    return roles.memberCounts(List.of(roleId)).getOrDefault(roleId, 0L);
  }

  private static void pageRange(int n, int s) {
    if (n < 1 || s < 1 || s > 100) bad();
  }

  private static void bad() {
    throw new BusinessException(CommonCode.VALIDATION_ERROR, "筛选或分页参数不符合要求");
  }

  /** 当前页角色及批量计数。 */
  public record RoleRow(
      /** 角色资料。 */
      Role role,
      /** 当前关联人数。 */
      long memberCount) {}

  /** 完整配置集合，不含隐式子树授权。 */
  public record GrantView(
      /** 明确菜单。 */
      Set<String> menuIds,
      /** 明确动作。 */
      Set<String> permissionCodes,
      /** 授权版本。 */
      long authRevision) {}

  /** 某用户当前角色。 */
  public record UserRoleView(
      /** 当前角色快照。 */
      List<Role> roles,
      /** 授权版本。 */
      long authRevision) {}

  /** 即使资料缺失也保留可撤销关联。 */
  public record Member(
      /** 用户ID。 */
      String userId,
      /** 可空用户投影。 */
      UserIdentity.Profile profile,
      /** 当前所属机构名，可空表示资料缺失。 */
      String institutionName,
      /** 当前部门名，可空表示机构直属或资料缺失。 */
      String departmentName,
      /** 此角色首次授予UTC时间。 */
      String joinedAt) {}

  /** 成员分页与集合版本。 */
  public record MemberPage(
      /** 分页结果。 */
      PageResult<Member> page,
      /** 授权版本。 */
      long authRevision) {}

  /**
   * 检查当前页候选关系，不改变用户分页或total。
   *
   * @param roleId 角色ID
   * @param ids 由F02候选接口得到的最多100个用户ID
   * @return 已关联ID
   */
  public Set<String> existingMembers(String roleId, Set<String> ids) {
    detail(roleId);
    if (ids == null || ids.size() > 100 || ids.stream().anyMatch(java.util.Objects::isNull)) bad();
    return roles.existingMembers(roleId, ids);
  }
}
