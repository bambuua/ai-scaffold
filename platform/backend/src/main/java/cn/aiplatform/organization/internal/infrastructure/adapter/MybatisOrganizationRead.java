package cn.aiplatform.organization.internal.infrastructure.adapter;

import cn.aiplatform.organization.internal.application.model.OrganizationFilter;
import cn.aiplatform.organization.internal.application.model.OrganizationPage;
import cn.aiplatform.organization.internal.application.model.OrganizationView;
import cn.aiplatform.organization.internal.application.port.OrganizationReadPort;
import cn.aiplatform.organization.internal.domain.model.Department;
import cn.aiplatform.organization.internal.domain.model.DepartmentFields;
import cn.aiplatform.organization.internal.domain.model.Institution;
import cn.aiplatform.organization.internal.domain.model.InstitutionFields;
import cn.aiplatform.organization.internal.domain.model.OrganizationError;
import cn.aiplatform.organization.internal.domain.model.OrganizationKind;
import cn.aiplatform.organization.internal.domain.model.OrganizationStatus;
import cn.aiplatform.organization.internal.infrastructure.persistence.entity.DepartmentEntity;
import cn.aiplatform.organization.internal.infrastructure.persistence.entity.InstitutionEntity;
import cn.aiplatform.organization.internal.infrastructure.persistence.mapper.DepartmentMapper;
import cn.aiplatform.organization.internal.infrastructure.persistence.mapper.InstitutionMapper;
import cn.aiplatform.organization.internal.infrastructure.persistence.mapper.OrganizationCountMapper;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** 存储投影适配：固定SQL列和参数化条件，数据库页码分页并批量统计当前页。 */
@Component
public class MybatisOrganizationRead implements OrganizationReadPort {
  /** 机构表的MyBatis-Plus映射，仅用于基础设施存取。 */
  private final InstitutionMapper institutions;

  /** 部门表的MyBatis-Plus映射，与机构实体独立。 */
  private final DepartmentMapper departments;

  /** 批量统计当前页下级数量，避免逐节点查询。 */
  private final OrganizationCountMapper counts;

  /** 用户权威统计公开接口。 */
  private final cn.aiplatform.user.api.UserMembership members;

  /** 机构和部门共用的查询范围。 */
  private final cn.aiplatform.authorization.persistence.ScopedReadPredicates scope;

  /** 当前请求是否需要保护关联投影。 */
  private final cn.aiplatform.authorization.contract.ScopedRead scopedRead;

  public MybatisOrganizationRead(
      InstitutionMapper institutions,
      DepartmentMapper departments,
      OrganizationCountMapper counts,
      cn.aiplatform.user.api.UserMembership members,
      cn.aiplatform.authorization.persistence.ScopedReadPredicates scope,
      cn.aiplatform.authorization.contract.ScopedRead scopedRead) {
    this.institutions = institutions;
    this.departments = departments;
    this.counts = counts;
    this.members = members;
    this.scope = scope;
    this.scopedRead = scopedRead;
  }

  /**
   * 根据页码查询数据库物理分页，并使用相同筛选统计总数。
   *
   * @param kind 机构或部门固定类型
   * @param f 筛选条件；页码从1开始，每页1至100条
   * @return 当前页数据、筛选总数及请求分页参数；越界页返回空数据
   */
  public OrganizationPage page(String kind, OrganizationFilter f) {
    validateFilter(kind, f);
    if (f.pageNum() < 1 || f.pageSize() < 1 || f.pageSize() > 100)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "页码须大于0，每页数量须为1–100");
    List<OrganizationView> records;
    long total;
    if (OrganizationKind.INSTITUTION.name().equals(kind)) {
      var page =
          institutions.selectPage(
              new com.baomidou.mybatisplus.extension.plugins.pagination.Page<InstitutionEntity>(
                  f.pageNum(), f.pageSize()),
              wrapper(new QueryWrapper<InstitutionEntity>(), f, OrganizationKind.INSTITUTION));
      records = page.getRecords().stream().map(this::view).toList();
      total = page.getTotal();
    } else {
      var page =
          departments.selectPage(
              new com.baomidou.mybatisplus.extension.plugins.pagination.Page<DepartmentEntity>(
                  f.pageNum(), f.pageSize()),
              wrapper(new QueryWrapper<DepartmentEntity>(), f, OrganizationKind.DEPARTMENT));
      records = page.getRecords().stream().map(this::view).toList();
      total = page.getTotal();
    }
    return new OrganizationPage(views(records), total, f.pageNum(), f.pageSize());
  }

  /**
   * 单条详情独立查询，不加载整个目录。
   *
   * @return 对象详情及版本ETag。
   * @param kind 机构或部门固定类型，必须来自允许集合。
   * @param id 稳定对象或任务标识，不存在或不可见应拒绝。
   */
  public OrganizationView detail(String kind, String id) {
    OrganizationView e;
    if (OrganizationKind.INSTITUTION.name().equals(kind)) {
      var query = new QueryWrapper<InstitutionEntity>().eq("id", id);
      scope.apply(query, kind);
      e = view(institutions.selectOne(query));
    } else {
      var query = new QueryWrapper<DepartmentEntity>().eq("id", id);
      scope.apply(query, kind);
      e = view(departments.selectOne(query));
    }
    if (e == null) throw new BusinessException(OrganizationError.ORG_NOT_FOUND, "组织不存在或不可见");
    return views(List.of(e)).getFirst();
  }

  /**
   * 显式导出最多10000条，超出容量拒绝而不静默截断。
   *
   * @return 纯文本XLSX工作簿字节。
   * @param kind 机构或部门固定类型，必须来自允许集合。
   * @param filter 与列表一致的资源筛选；不包含分页截断。
   */
  public List<OrganizationView> export(String kind, OrganizationFilter filter) {
    validateFilter(kind, filter);
    List<OrganizationView> records =
        OrganizationKind.INSTITUTION.name().equals(kind)
            ? institutions
                .selectList(
                    wrapper(
                            new QueryWrapper<InstitutionEntity>(),
                            filter,
                            OrganizationKind.INSTITUTION)
                        .last("LIMIT 10001"))
                .stream()
                .map(this::view)
                .toList()
            : departments
                .selectList(
                    wrapper(
                            new QueryWrapper<DepartmentEntity>(),
                            filter,
                            OrganizationKind.DEPARTMENT)
                        .last("LIMIT 10001"))
                .stream()
                .map(this::view)
                .toList();
    if (records.size() > 10000)
      throw new BusinessException(OrganizationError.ORG_CAPACITY_LIMIT, "当前导出最多10000条，请缩小范围");
    return views(records);
  }

  @Override
  public Map<String, String> codes(String kind, Set<String> ids) {
    var result = new HashMap<String, String>();
    var ordered = new ArrayList<>(ids);
    // 分批绑定ID，避免大量引用形成单条无界IN语句。
    for (int start = 0; start < ordered.size(); start += 1000) {
      var batch = ordered.subList(start, Math.min(start + 1000, ordered.size()));
      if (OrganizationKind.INSTITUTION.name().equals(kind)) {
        var query = new QueryWrapper<InstitutionEntity>().in("id", batch);
        scope.apply(query, kind);
        institutions.selectList(query).forEach(row -> result.put(row.getId(), row.getCode()));
      } else {
        var query = new QueryWrapper<DepartmentEntity>().in("id", batch);
        scope.apply(query, kind);
        departments.selectList(query).forEach(row -> result.put(row.getId(), row.getCode()));
      }
    }
    return Map.copyOf(result);
  }

  /** 固定类型与筛选组合先校验，禁止把部门列条件应用到机构表。 */
  private void validateFilter(String kind, OrganizationFilter filter) {
    try {
      var type = OrganizationKind.valueOf(kind);
      if (type == OrganizationKind.INSTITUTION && filter.institutionId() != null)
        throw new IllegalArgumentException();
      if (filter.status() != null) OrganizationStatus.valueOf(filter.status());
    } catch (IllegalArgumentException | NullPointerException e) {
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "组织类型或筛选组合无效");
    }
  }

  private <T> QueryWrapper<T> wrapper(
      QueryWrapper<T> w, OrganizationFilter f, OrganizationKind kind) {
    scope.apply(w, kind.name());
    if (f.institutionId() != null) {
      if (f.includeSubInstitutions()) {
        // 在数据库确定机构子树；COUNT、LIMIT分页和导出复用同一条件，不能内存截页。
        // UNION DISTINCT消除重复节点，避免异常环导致同一部门重复计数。
        institutionSubtree(w, "institution_id", f.institutionId());
      } else w.eq("institution_id", f.institutionId());
    }
    if (f.parentId() != null) {
      if ("ROOT".equals(f.parentId())) w.isNull("parent_id");
      else if (kind == OrganizationKind.INSTITUTION && f.includeSubInstitutions())
        institutionSubtree(w, "id", f.parentId());
      else w.eq("parent_id", f.parentId());
    }
    if (f.status() != null) w.eq("status", f.status());
    if (f.type() != null) w.eq("type_code", f.type());
    if (f.keyword() != null && !f.keyword().isBlank()) {
      String keyword = f.keyword().strip();
      // 编码只包含ASCII字符；中文只搜索名称，避免MySQL尝试把中文转成ASCII。
      boolean canMatchCode = keyword.codePoints().allMatch(value -> value <= 127);
      w.and(
          condition -> {
            condition.like("name", keyword);
            if (canMatchCode) condition.or().like("code", keyword);
          });
    }
    return w.orderByAsc("sort_order", "name", "id");
  }

  /** 固定列名只由本适配器提供；机构/部门范围共用数据库子树条件。 */
  private <T> void institutionSubtree(QueryWrapper<T> query, String column, String rootId) {
    query.apply(
        column
            + " IN (WITH RECURSIVE institution_scope(id) AS ("
            + "SELECT id FROM sys_institution WHERE id={0} "
            + "UNION DISTINCT SELECT child.id FROM sys_institution child "
            + "INNER JOIN institution_scope parent ON child.parent_id=parent.id) "
            + "SELECT id FROM institution_scope)",
        rootId);
  }

  /** 当前页批量统计，祖先按需加载并在请求内缓存，不加载整棵树。 */
  private List<OrganizationView> views(List<OrganizationView> records) {
    if (records.isEmpty()) return List.of();
    // 受限请求不返回未独立授权的成员数、下级数及祖先信息。
    if (scopedRead.current(records.getFirst().kind()) != null)
      return records.stream()
          .map(
              n ->
                  n.withTree(
                      List.of(n.id()),
                      0,
                      0,
                      OrganizationKind.INSTITUTION.name().equals(n.kind()) ? n.name() : null))
          .toList();
    var ids = records.stream().map(OrganizationView::id).toList();
    boolean institution = OrganizationKind.INSTITUTION.name().equals(records.getFirst().kind());
    var children =
        countMap(institution ? counts.institutionChildren(ids) : counts.departmentChildren(ids));
    var depts = institution ? countMap(counts.institutionDepartments(ids)) : Map.<String, Long>of();
    // 汇总查询的每行显示实际所属机构，批量读取以免逐行查询。
    var ownerNames =
        institution
            ? Map.<String, String>of()
            : institutions
                .selectByIds(
                    records.stream().map(OrganizationView::institutionId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(InstitutionEntity::getId, InstitutionEntity::getName));
    var memberCounts = members.counts(institution ? "INSTITUTION" : "DEPARTMENT", ids);
    var cache = new HashMap<String, OrganizationView>();
    records.forEach(n -> cache.put(n.id(), n));
    Function<String, OrganizationView> loader =
        id ->
            cache.computeIfAbsent(
                id,
                key ->
                    institution
                        ? view(institutions.selectById(key))
                        : view(departments.selectById(key)));
    return records.stream()
        .map(
            n ->
                n.withTree(
                        path(n.id(), loader),
                        children.getOrDefault(n.id(), 0L),
                        depts.getOrDefault(n.id(), 0L),
                        institution ? n.name() : ownerNames.get(n.institutionId()))
                    .withMembers(memberCounts.getOrDefault(n.id(), 0L)))
        .toList();
  }

  private OrganizationView view(InstitutionEntity e) {
    return e == null
        ? null
        : OrganizationView.institution(
            new Institution(
                e.getId(),
                e.getParentId(),
                new InstitutionFields(
                    e.getCode(),
                    e.getName(),
                    e.getTypeCode(),
                    e.getShortName(),
                    e.getManagerUserId(),
                    e.getContactName(),
                    e.getContactPhone(),
                    e.getDescription(),
                    e.getSortOrder()),
                e.getStatus(),
                e.getVersion(),
                time(e.getCreatedAt()),
                time(e.getUpdatedAt())),
            List.of(),
            0,
            0);
  }

  private OrganizationView view(DepartmentEntity e) {
    return e == null
        ? null
        : OrganizationView.department(
            new Department(
                e.getId(),
                e.getInstitutionId(),
                e.getParentId(),
                new DepartmentFields(
                    e.getCode(),
                    e.getName(),
                    e.getTypeCode(),
                    e.getManagerUserId(),
                    e.getDescription(),
                    e.getSortOrder()),
                e.getStatus(),
                e.getVersion(),
                time(e.getCreatedAt()),
                time(e.getUpdatedAt())),
            List.of(),
            0);
  }

  private String time(LocalDateTime value) {
    return value == null ? null : value.toInstant(ZoneOffset.UTC).toString();
  }

  private Map<String, Long> countMap(List<OrganizationCountMapper.Count> list) {
    return list.stream()
        .collect(
            Collectors.toMap(
                OrganizationCountMapper.Count::id, OrganizationCountMapper.Count::total));
  }

  private List<String> path(String id, Function<String, OrganizationView> loader) {
    var path = new ArrayList<String>();
    var visited = new HashSet<String>();
    while (id != null) {
      if (!visited.add(id)) throw new BusinessException(OrganizationError.ORG_CYCLE, "组织层级异常");
      path.add(id);
      var n = loader.apply(id);
      if (n == null) throw new BusinessException(OrganizationError.ORG_PARENT_NOT_FOUND, "组织上级缺失");
      id = n.parentId();
    }
    Collections.reverse(path);
    return List.copyOf(path);
  }
}
