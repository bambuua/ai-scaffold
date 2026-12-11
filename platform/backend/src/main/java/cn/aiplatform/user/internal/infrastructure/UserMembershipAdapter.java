package cn.aiplatform.user.internal.infrastructure;

import cn.aiplatform.user.api.UserMembership;
import cn.aiplatform.user.internal.domain.UserStatus;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 用户是成员归属权威，组织模块只调用此公开能力。 */
@Component
public class UserMembershipAdapter implements UserMembership {
  /** 用户表聚合映射。 */
  private final UserMapper users;

  /** 不可变历史映射。 */
  private final UserHistoryMapper history;

  public UserMembershipAdapter(UserMapper users, UserHistoryMapper history) {
    this.users = users;
    this.history = history;
  }

  @Override
  public Map<String, Long> counts(String kind, List<String> ids) {
    if (ids.isEmpty()) return Map.of();
    boolean institution = "INSTITUTION".equals(kind);
    String column = institution ? "institution_id" : "department_id";
    var q =
        new QueryWrapper<UserEntity>()
            .select(column + " AS node_id", "COUNT(*) AS member_count")
            .in(column, ids)
            .groupBy(column);
    if (institution) q.isNull("department_id");
    var result = new HashMap<String, Long>();
    users
        .selectMaps(q)
        .forEach(
            row ->
                result.put(
                    row.get("node_id").toString(), ((Number) row.get("member_count")).longValue()));
    return result;
  }

  @Override
  public boolean referenced(String kind, String id, boolean historical) {
    boolean institution = "INSTITUTION".equals(kind);
    if (historical) {
      String from = institution ? "from_institution_id" : "from_department_id";
      String to = institution ? "to_institution_id" : "to_department_id";
      return history.selectCount(new QueryWrapper<UserHistoryEntity>().eq(from, id).or().eq(to, id))
          > 0;
    }
    String table = institution ? "sys_institution" : "sys_department";
    String column = institution ? "institution_id" : "department_id";
    return users.selectCount(
            new QueryWrapper<UserEntity>()
                .eq("status", UserStatus.ACTIVE)
                .apply(
                    column
                        + " IN (WITH RECURSIVE scope(id) AS (SELECT id FROM "
                        + table
                        + " WHERE id={0} UNION DISTINCT SELECT c.id FROM "
                        + table
                        + " c JOIN scope p ON c.parent_id=p.id) SELECT id FROM scope)",
                    id))
        > 0;
  }

  @Override
  public boolean active(String id) {
    var user = users.selectById(id);
    return user != null && user.getStatus() == UserStatus.ACTIVE;
  }
}
