package cn.aiplatform.authorization.internal.menu.infrastructure.persistence;

import cn.aiplatform.authorization.internal.menu.application.MenuStore;
import cn.aiplatform.authorization.internal.menu.domain.MenuError;
import cn.aiplatform.authorization.internal.menu.domain.MenuNode;
import cn.aiplatform.authorization.internal.menu.domain.MenuType;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.web.PageResult;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.stereotype.Repository;

/** MyBatis-Plus适配；查询计数和LIMIT留在数据库。 */
@Repository
public class MybatisMenuStore implements MenuStore {
  /** 菜单SQL映射，应用层不可直接使用。 */
  private final MenuMapper mapper;

  public MybatisMenuStore(MenuMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public void lock() {
    mapper.lockState();
  }

  @Override
  public long revision() {
    return mapper.revision();
  }

  @Override
  public void advance() {
    mapper.advance();
  }

  @Override
  public MenuNode find(String id) {
    return node(mapper.selectOne(new QueryWrapper<MenuEntity>().eq("id", id).isNull("deleted_at")));
  }

  @Override
  public List<MenuNode> all() {
    var rows =
        mapper.selectList(
            new QueryWrapper<MenuEntity>()
                .isNull("deleted_at")
                .orderByAsc("sort_order", "name", "id")
                .last("LIMIT 1001"));
    if (rows.size() > 1000)
      throw new BusinessException(MenuError.MENU_CAPACITY_EXCEEDED, "菜单数量超出当前版本容量，请联系管理员");
    return rows.stream().map(this::node).toList();
  }

  @Override
  public PageResult<MenuNode> page(Filter f) {
    var q =
        new QueryWrapper<MenuEntity>().isNull("deleted_at").ne(f.layout(), "type", MenuType.BUTTON);
    if (!f.global()) {
      if (f.parentId() == null) q.isNull("parent_id");
      else q.eq("parent_id", f.parentId());
    }
    if (f.keyword() != null && !f.keyword().isBlank()) {
      String k = f.keyword().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
      // 编码为ASCII列，中文关键词只检索名称，避免字符集混合比较异常。
      if (k.chars().allMatch(c -> c < 128)) q.and(w -> w.like("name", k).or().like("code", k));
      else q.like("name", k);
    }
    q.eq(f.type() != null, "type", f.type())
        .eq(f.status() != null, "status", f.status())
        .orderByAsc("sort_order", "name", "id");
    var p = mapper.selectPage(new Page<MenuEntity>(f.pageNum(), f.pageSize()), q);
    return new PageResult<>(
        p.getRecords().stream().map(this::node).toList(), p.getTotal(), f.pageNum(), f.pageSize());
  }

  @Override
  public void insert(MenuNode n) {
    try {
      mapper.insert(entity(n));
    } catch (org.springframework.dao.DuplicateKeyException e) {
      // 只识别约束名，不把含SQL和用户输入的底层错误传给页面。
      if (e.getMessage() != null
          && (e.getMessage().contains("uk_menu_page") || e.getMessage().contains("uk_menu_action")))
        throw new BusinessException(MenuError.PAGE_ALREADY_BOUND, "页面或动作已经绑定，不能重复创建");
      throw new BusinessException(MenuError.MENU_CODE_EXISTS, "菜单编码已使用或已保留，请更换编码");
    }
  }

  @Override
  public void update(MenuNode n, long version) {
    if (mapper.update(
            entity(n),
            new UpdateWrapper<MenuEntity>()
                .eq("id", n.id())
                .eq("version", version)
                .isNull("deleted_at"))
        != 1) throw new BusinessException(CommonCode.ETAG_MISMATCH, "菜单已变化，请刷新后重试");
  }

  @Override
  public void delete(String id, long version) {
    if (mapper.update(
            null,
            new UpdateWrapper<MenuEntity>()
                .eq("id", id)
                .eq("version", version)
                .isNull("deleted_at")
                .set("deleted_at", LocalDateTime.now(ZoneOffset.UTC))
                .set("version", version + 1))
        != 1) throw new BusinessException(CommonCode.ETAG_MISMATCH, "菜单已变化，请刷新后重试");
  }

  @Override
  public long references(String id) {
    return mapper.references(id);
  }

  private MenuNode node(MenuEntity e) {
    return e == null
        ? null
        : new MenuNode(
            e.getId(),
            e.getCode(),
            e.getName(),
            e.getType(),
            e.getParentId(),
            e.getPageKey(),
            e.getActionKey(),
            e.getPermissionCode(),
            e.getIconKey(),
            e.getSortOrder(),
            e.getStatus(),
            e.getHidden(),
            e.getDescription(),
            e.getProtectedNode(),
            e.getVersion(),
            e.getUpdatedAt(),
            e.getUpdatedBy(),
            e.getRoutePath());
  }

  private MenuEntity entity(MenuNode n) {
    var e = new MenuEntity();
    e.setId(n.id());
    e.setCode(n.code());
    e.setName(n.name());
    e.setType(n.type());
    e.setParentId(n.parentId());
    e.setPageKey(n.pageKey());
    e.setRoutePath(n.routePath());
    e.setActionKey(n.actionKey());
    e.setPermissionCode(n.permissionCode());
    e.setIconKey(n.iconKey());
    e.setSortOrder(n.sortOrder());
    e.setStatus(n.status());
    e.setHidden(n.hidden());
    e.setDescription(n.description());
    e.setProtectedNode(n.protectedNode());
    e.setVersion(n.version());
    e.setUpdatedBy(n.updatedBy());
    e.setCreatedBy(n.updatedBy());
    return e;
  }
}
