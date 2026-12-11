package cn.aiplatform.authorization.internal.resource.infrastructure.persistence;

import cn.aiplatform.authorization.internal.resource.application.ResourceStore;
import cn.aiplatform.authorization.internal.resource.domain.ApiResource;
import cn.aiplatform.shared.web.PageResult;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;

/** MyBatis-Plus接口目录适配；管理列表使用数据库COUNT及LIMIT/OFFSET。 */
@Repository
public class MybatisResourceStore implements ResourceStore {
  @Override
  public Set<String> grantedEndpoints(String userId) {
    return Set.copyOf(mapper.grantedEndpoints(userId));
  }

  @Override
  public java.util.Map<String, Set<String>> menuBindings() {
    return mapper.menuBindings().stream()
        .collect(
            Collectors.groupingBy(
                ResourceMapper.MenuBinding::menuId,
                Collectors.mapping(ResourceMapper.MenuBinding::apiId, Collectors.toSet())));
  }

  /** 接口实体及关联的持久化边界。 */
  private final ResourceMapper mapper;

  public MybatisResourceStore(ResourceMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public boolean initialized() {
    return mapper.initialized();
  }

  @Override
  public void initializedComplete() {
    mapper.complete();
  }

  @Override
  public void register(ApiResource r) {
    var old = mapper.selectById(r.id());
    if (old != null) {
      // 仅更新代码声明；保留管理员启停状态，路径改变视为一个新接口。
      old.setName(r.name());
      old.setPermissionCode(r.permissionCode());
      mapper.updateById(old);
      return;
    }
    var e = new ApiEntity();
    e.setId(r.id());
    e.setMethod(r.method());
    e.setPath(r.path());
    e.setName(r.name());
    e.setPermissionCode(r.permissionCode());
    e.setEnabled(r.enabled());
    mapper.insert(e);
  }

  @Override
  public void migrateLegacy() {
    mapper.migrateLegacy();
    mapper.migrateBindings();
  }

  @Override
  public List<ApiResource> all() {
    var rows =
        mapper.selectList(
            new LambdaQueryWrapper<ApiEntity>()
                .orderByAsc(ApiEntity::getPath, ApiEntity::getMethod)
                .last("LIMIT 2001"));
    if (rows.size() > 2000) throw new IllegalStateException("接口目录超过2000项容量，须先调整已确认容量设计");
    return rows.stream().map(MybatisResourceStore::view).toList();
  }

  @Override
  public PageResult<ApiResource> page(String keyword, int pageNum, int pageSize) {
    var q = new LambdaQueryWrapper<ApiEntity>();
    if (keyword != null && !keyword.isBlank())
      q.and(w -> w.like(ApiEntity::getName, keyword).or().like(ApiEntity::getPath, keyword));
    q.orderByAsc(ApiEntity::getPath, ApiEntity::getMethod);
    var p = mapper.selectPage(new Page<ApiEntity>(pageNum, pageSize), q);
    return new PageResult<>(
        p.getRecords().stream().map(MybatisResourceStore::view).toList(),
        p.getTotal(),
        pageNum,
        pageSize);
  }

  @Override
  public Set<String> roleApis(String id) {
    return Set.copyOf(mapper.roleApis(id));
  }

  @Override
  public Set<String> menuApis(String id) {
    return Set.copyOf(mapper.menuApis(id));
  }

  @Override
  public void replaceRoleApis(String id, Set<String> values) {
    var old = roleApis(id);
    var removed = minus(old, values);
    var added = minus(values, old);
    if (!removed.isEmpty()) mapper.removeRole(id, removed);
    if (!added.isEmpty()) mapper.addRole(id, added);
  }

  @Override
  public void replaceMenuApis(String id, Set<String> values) {
    var old = menuApis(id);
    var removed = minus(old, values);
    var added = minus(values, old);
    if (!removed.isEmpty()) mapper.removeMenu(id, removed);
    if (!added.isEmpty()) mapper.addMenu(id, added);
  }

  @Override
  public boolean allowed(String userId, String method, String path) {
    return mapper.allowed(userId, method, path);
  }

  private static Set<String> minus(Set<String> a, Set<String> b) {
    return a.stream().filter(v -> !b.contains(v)).collect(Collectors.toSet());
  }

  private static ApiResource view(ApiEntity e) {
    return new ApiResource(
        e.getId(), e.getMethod(), e.getPath(), e.getName(), e.getPermissionCode(), e.getEnabled());
  }
}
