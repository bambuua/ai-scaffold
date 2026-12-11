package cn.aiplatform.authorization.internal.scope.infrastructure.persistence;

import cn.aiplatform.authorization.internal.scope.application.ScopeStore;
import cn.aiplatform.authorization.internal.scope.domain.DataScopeRule;
import cn.aiplatform.authorization.internal.scope.domain.DataScopeRule.ResourceType;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** 数据范围规则的参数化存取。 */
@Repository
public class MybatisScopeStore implements ScopeStore {
  @Override
  public Set<ResourceType> openTypes(String roleId) {
    return Set.copyOf(mapper.openTypes(roleId));
  }

  @Override
  public void replaceOpen(String roleId, Set<ResourceType> types) {
    mapper.clearOpen(roleId);
    types.forEach(type -> mapper.addOpen(roleId, type));
  }

  @Override
  public boolean openFor(String userId, String method, String path, ResourceType type) {
    return mapper.openFor(userId, method, path, type);
  }

  @Override
  public cn.aiplatform.shared.web.PageResult<Example> preview(
      ResourceType type,
      List<cn.aiplatform.authorization.contract.ScopedRead.Rule> rules,
      int pageNum,
      int pageSize) {
    var query = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object>();
    cn.aiplatform.authorization.persistence.ScopedReadPredicates.restrict(
        query, type.name(), rules);
    var page =
        mapper.preview(
            new com.baomidou.mybatisplus.extension.plugins.pagination.Page<Example>(
                pageNum, pageSize),
            type,
            query.orderByAsc("id"));
    return new cn.aiplatform.shared.web.PageResult<>(
        page.getRecords(), page.getTotal(), pageNum, pageSize);
  }

  /** 角色和资源规则的数据库映射。 */
  private final DataScopeMapper mapper;

  public MybatisScopeStore(DataScopeMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public List<DataScopeRule> matching(
      String userId, String method, String path, ResourceType type) {
    return mapper.matching(userId, method, path, type);
  }

  @Override
  public List<DataScopeRule> rules(String roleId) {
    return mapper.rules(roleId);
  }

  @Override
  public void replace(String roleId, Set<DataScopeRule> rules, String actor) {
    var before = Set.copyOf(mapper.rules(roleId));
    before.stream().filter(r -> !rules.contains(r)).forEach(r -> mapper.remove(roleId, r));
    rules.stream()
        .filter(r -> !before.contains(r))
        .forEach(r -> mapper.add(UUID.randomUUID().toString(), roleId, r, actor));
  }

  @Override
  public boolean activeAnchor(String type, String id) {
    return mapper.activeAnchor(type, id);
  }
}
