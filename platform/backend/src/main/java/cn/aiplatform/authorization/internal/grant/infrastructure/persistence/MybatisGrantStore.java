package cn.aiplatform.authorization.internal.grant.infrastructure.persistence;

import cn.aiplatform.authorization.internal.grant.application.GrantStore;
import cn.aiplatform.shared.web.PageResult;
import java.util.Set;
import org.springframework.stereotype.Repository;

/** 只更新差异，保留原有创建人和时间。 */
@Repository
public class MybatisGrantStore implements GrantStore {
  /** 实例授权关系读写。 */
  private final GrantMapper mapper;

  public MybatisGrantStore(GrantMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public Set<String> sources(Access a) {
    return mapper.sources(a.userId(), a);
  }

  @Override
  public PageResult<Row> page(Filter f) {
    var page =
        mapper.page(
            new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(
                f.pageNum(), f.pageSize()),
            f);
    return new PageResult<>(page.getRecords(), page.getTotal(), f.pageNum(), f.pageSize());
  }

  @Override
  public Set<String> actions(Target t) {
    return mapper.actions(t);
  }

  @Override
  public boolean active(Target t) {
    return mapper.active(t) != null;
  }

  @Override
  public boolean includes(String userId, Target t) {
    return mapper.includes(userId, t);
  }

  @Override
  public void change(Target t, Set<String> added, Set<String> removed, String actor) {
    if (!removed.isEmpty()) mapper.remove(t, removed);
    if (!added.isEmpty()) mapper.add(t, added, actor);
  }
}
