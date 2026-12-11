package cn.aiplatform.authorization.persistence;

import cn.aiplatform.authorization.contract.ScopedRead;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.util.List;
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
    query.and(
        union -> {
          for (var rule : rules) {
            union.or(one -> append(one, type, rule));
          }
        });
  }

  private static <T> void append(QueryWrapper<T> query, String type, ScopedRead.Rule rule) {
    switch (rule.kind()) {
      case "SELF" -> query.eq("id", rule.anchor());
      case "INSTANCE" -> query.eq("id", rule.anchor()).eq("status", "ACTIVE");
      case "INSTITUTION", "DEPARTMENT" -> {
        boolean institution = rule.kind().equals("INSTITUTION");
        String table = institution ? "sys_institution" : "sys_department";
        String column =
            institution
                ? ("INSTITUTION".equals(type) ? "id" : "institution_id")
                : ("DEPARTMENT".equals(type) ? "id" : "department_id");
        String anchor = "SELECT id FROM " + table + " WHERE id={0} AND status='ACTIVE'";
        if (rule.descendants())
          query.apply(
              column
                  + " IN (WITH RECURSIVE permitted(id) AS ("
                  + anchor
                  + " UNION DISTINCT SELECT c.id FROM "
                  + table
                  + " c JOIN permitted p ON c.parent_id=p.id) SELECT id FROM permitted)",
              rule.anchor());
        else query.apply(column + " IN (" + anchor + ")", rule.anchor());
      }
      default -> query.apply("1=0");
    }
  }
}
