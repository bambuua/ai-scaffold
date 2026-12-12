package cn.aiplatform.authorization.persistence;

import cn.aiplatform.authorization.contract.ScopedRead;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.stereotype.Component;

/** 将范围规则翻译成固定表列与绑定参数，分页与导出共同使用。 */
@Component
public class ScopedReadPredicates {
  /** 当前请求的可信范围。 */
  private final ScopedRead scopes;

  public ScopedReadPredicates(ScopedRead scopes) {
    this.scopes = scopes;
  }

  /**
   * 为资源查询追加范围交集。
   *
   * @param query 基础查询
   * @param type 固定资源类型
   * @param <T> 资源实体
   * @return 是否处于受限模式
   */
  public <T> boolean apply(QueryWrapper<T> query, String type) {
    List<ScopedRead.Rule> rules = scopes.current(type);
    if (rules == null) return false;
    restrict(query, type, rules);
    return true;
  }

  /**
   * 将同一策略应用于实际查询或管理员预览。
   *
   * @param query 基础查询
   * @param type 固定资源类型
   * @param rules 已解析规则
   * @param <T> 资源投影
   */
  public static <T> void restrict(QueryWrapper<T> query, String type, List<ScopedRead.Rule> rules) {
    if (rules.contains(ScopedRead.Rule.OPEN)) return;
    if (rules.isEmpty()) {
      query.apply("1=0");
      return;
    }
    // 同一层级语义只展开一次，指定用户与本人仍按各自的启用条件匹配。
    var groups = new LinkedHashMap<Group, Set<String>>();
    for (var rule : rules) {
      groups
          .computeIfAbsent(
              new Group(rule.kind(), rule.descendants()), ignored -> new LinkedHashSet<>())
          .add(rule.anchor());
    }
    query.and(
        union -> groups.forEach((group, ids) -> union.or(one -> append(one, type, group, ids))));
  }

  private record Group(String kind, boolean descendants) {}

  private static <T> void append(QueryWrapper<T> query, String type, Group group, Set<String> ids) {
    // 只构建框架参数序号，任何锚点值均由 MyBatis 绑定。
    String idFilter =
        IntStream.range(0, ids.size())
            .mapToObj(i -> "{" + i + "}")
            .collect(Collectors.joining(",", "id IN (", ")"));
    switch (group.kind()) {
      case "SELF", "INSTANCE" -> {
        // 用户范围投影到单条归属记录，绝不沿机构或部门展开。
        switch (type) {
          case "INSTITUTION" ->
              query.apply(
                  "id IN (SELECT institution_id FROM sys_user WHERE "
                      + idFilter
                      + " AND status='ACTIVE')",
                  ids.toArray());
          case "DEPARTMENT" ->
              query.apply(
                  "id IN (SELECT department_id FROM sys_user WHERE "
                      + idFilter
                      + " AND status='ACTIVE')",
                  ids.toArray());
          case "USER" -> {
            query.in("id", ids);
            if ("INSTANCE".equals(group.kind())) query.eq("status", "ACTIVE");
          }
          default -> query.apply("1=0");
        }
      }
      case "INSTITUTION", "DEPARTMENT" -> {
        boolean institution = group.kind().equals("INSTITUTION");
        String table = institution ? "sys_institution" : "sys_department";
        String column =
            institution
                ? ("INSTITUTION".equals(type) ? "id" : "institution_id")
                : ("DEPARTMENT".equals(type) ? "id" : "department_id");
        String anchor = "SELECT id FROM " + table + " WHERE " + idFilter + " AND status='ACTIVE'";
        // 部门匹配完成后才读取归属机构，禁止扩大为整个机构子树。
        boolean projectDepartment = !institution && "INSTITUTION".equals(type);
        String selection =
            projectDepartment
                ? "SELECT institution_id FROM sys_department WHERE id IN ("
                : column + " IN (";
        String prefix = projectDepartment ? "id IN (" + selection : selection;
        String suffix = projectDepartment ? "))" : ")";
        if (group.descendants())
          query.apply(
              prefix
                  + "WITH RECURSIVE permitted(id) AS ("
                  + anchor
                  + " UNION DISTINCT SELECT c.id FROM "
                  + table
                  + " c JOIN permitted p ON c.parent_id=p.id) SELECT id FROM permitted"
                  + suffix,
              ids.toArray());
        else query.apply(prefix + anchor + suffix, ids.toArray());
      }
      default -> query.apply("1=0");
    }
  }
}
