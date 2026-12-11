package cn.aiplatform.user.internal.infrastructure;

import cn.aiplatform.organization.api.OrganizationDirectory;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.user.api.UserIdentity;
import cn.aiplatform.user.internal.domain.UserStatus;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.stereotype.Component;

/** 身份快照来自用户权威表，组织状态通过公开目录验证。 */
@Component
public class UserIdentityAdapter implements UserIdentity {
  /** 用户权威持久化。 */
  private final UserMapper mapper;

  /** 组织公开校验。 */
  private final OrganizationDirectory organizations;

  public UserIdentityAdapter(UserMapper mapper, OrganizationDirectory organizations) {
    this.mapper = mapper;
    this.organizations = organizations;
  }

  @Override
  public Snapshot byUsername(String username) {
    return snapshot(mapper.selectOne(new QueryWrapper<UserEntity>().eq("username", username)));
  }

  @Override
  public Snapshot byId(String id) {
    return snapshot(mapper.selectById(id));
  }

  @Override
  public java.util.List<Snapshot> lockByIds(java.util.List<String> ids) {
    checkBatch(ids);
    if (ids.isEmpty()) return java.util.List.of();
    return mapper
        .selectList(
            new QueryWrapper<UserEntity>().in("id", ids).orderByAsc("id").last("FOR UPDATE"))
        .stream()
        .map(this::snapshot)
        .toList();
  }

  @Override
  public java.util.List<Profile> profiles(java.util.List<String> ids) {
    checkBatch(ids);
    if (ids.isEmpty()) return java.util.List.of();
    return mapper.selectByIds(ids).stream()
        .map(
            e ->
                new Profile(
                    e.getId(),
                    e.getUsername(),
                    e.getDisplayName(),
                    e.getInstitutionId(),
                    e.getDepartmentId(),
                    e.getStatus().name()))
        .toList();
  }

  private void checkBatch(java.util.List<String> ids) {
    if (ids == null || ids.size() > 100 || ids.stream().anyMatch(java.util.Objects::isNull))
      throw new IllegalArgumentException("用户公开批量查询最多100项且ID不可为空");
  }

  private Snapshot snapshot(UserEntity e) {
    if (e == null) return null;
    boolean valid = true;
    try {
      organizations.validateAssignment(e.getInstitutionId(), e.getDepartmentId());
    } catch (BusinessException ex) {
      valid = false;
    }
    return new Snapshot(
        e.getId(),
        e.getUsername(),
        e.getDisplayName(),
        e.getInstitutionId(),
        e.getDepartmentId(),
        e.getAccessVersion(),
        e.getStatus() == UserStatus.ACTIVE,
        valid);
  }
}
