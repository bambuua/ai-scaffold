package cn.aiplatform.security.internal.infrastructure.persistence;

import cn.aiplatform.security.internal.application.port.RegistrationStore;
import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.security.internal.domain.RegistrationApplication;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.web.PageResult;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Repository;

/** Registration存储适配，只在基础设施使用Mapper/SQL。 */
@Repository
public class MybatisRegistrationStore implements RegistrationStore {
  /** 当前聚合Mapper。 */
  private final RegistrationApplicationMapper mapper;

  public MybatisRegistrationStore(RegistrationApplicationMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public RegistrationApplication find(String id) {
    return domain(mapper.selectById(id));
  }

  @Override
  public RegistrationApplication pending(String username) {
    return domain(
        mapper.selectOne(
            new QueryWrapper<RegistrationApplicationEntity>().eq("pending_username", username)));
  }

  @Override
  public RegistrationApplication lock(String id) {
    return domain(
        mapper.selectOne(
            new QueryWrapper<RegistrationApplicationEntity>().eq("id", id).last("FOR UPDATE")));
  }

  @Override
  public void insert(RegistrationApplication value) {
    mapper.insert(entity(value));
  }

  @Override
  public void save(RegistrationApplication value, long expected) {
    if (mapper.update(
            entity(value),
            new QueryWrapper<RegistrationApplicationEntity>()
                .eq("id", value.id())
                .eq("version", expected))
        != 1) throw new BusinessException(AuthError.REGISTRATION_ALREADY_PROCESSED, "申请已处理，请刷新");
  }

  @Override
  public PageResult<RegistrationApplication> page(
      String keyword, String state, int pageNum, int pageSize) {
    var q = new QueryWrapper<RegistrationApplicationEntity>();
    if (keyword != null && !keyword.isBlank())
      q.and(
          w -> {
            w.like("display_name", keyword);
            if (keyword.chars().allMatch(c -> c < 128)) w.or().like("username", keyword);
          });
    if (state != null) q.eq("state", state);
    q.orderByDesc("created_at", "id");
    var p = mapper.selectPage(new Page<RegistrationApplicationEntity>(pageNum, pageSize), q);
    return new PageResult<>(
        p.getRecords().stream().map(this::domain).toList(), p.getTotal(), pageNum, pageSize);
  }

  private RegistrationApplication domain(RegistrationApplicationEntity e) {
    if (e == null) return null;
    return new RegistrationApplication(
        e.getId(),
        e.getUsername(),
        e.getDisplayName(),
        e.getEmail(),
        e.getDescription(),
        e.getState(),
        e.getPendingUsername(),
        e.getUserId(),
        e.getReviewedBy(),
        e.getReviewReason(),
        e.getReviewedAt(),
        e.getCreatedAt(),
        e.getUpdatedAt(),
        e.getVersion());
  }

  private RegistrationApplicationEntity entity(RegistrationApplication value) {
    var e = new RegistrationApplicationEntity();
    e.setId(value.id());
    e.setUsername(value.username());
    e.setDisplayName(value.displayName());
    e.setEmail(value.email());
    e.setDescription(value.description());
    e.setState(value.state());
    e.setPendingUsername(value.pendingUsername());
    e.setUserId(value.userId());
    e.setReviewedBy(value.reviewedBy());
    e.setReviewReason(value.reviewReason());
    e.setReviewedAt(value.reviewedAt());
    e.setCreatedAt(value.createdAt());
    e.setUpdatedAt(value.updatedAt());
    e.setVersion(value.version());
    return e;
  }
}
