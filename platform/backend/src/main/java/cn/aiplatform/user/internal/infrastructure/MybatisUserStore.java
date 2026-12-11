package cn.aiplatform.user.internal.infrastructure;

import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.web.PageResult;
import cn.aiplatform.user.internal.application.UserFilter;
import cn.aiplatform.user.internal.application.UserStore;
import cn.aiplatform.user.internal.domain.UserAccount;
import cn.aiplatform.user.internal.domain.UserAction;
import cn.aiplatform.user.internal.domain.UserError;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

/** 用户存储适配，SQL、实体与分页技术细节留在基础设施。 */
@Repository
public class MybatisUserStore implements UserStore {
  /** 用户权威表映射。 */
  private final UserMapper users;

  /** 不可变归属历史映射。 */
  private final UserHistoryMapper histories;

  /** 可靠事件追加映射。 */
  private final UserEventMapper events;

  /** 平台JSON配置。 */
  private final ObjectMapper json;

  /** 当前用户读取的数据库范围谓词。 */
  private final cn.aiplatform.authorization.persistence.ScopedReadPredicates scope;

  public MybatisUserStore(
      UserMapper users,
      UserHistoryMapper histories,
      UserEventMapper events,
      ObjectMapper json,
      cn.aiplatform.authorization.persistence.ScopedReadPredicates scope) {
    this.users = users;
    this.histories = histories;
    this.events = events;
    this.json = json;
    this.scope = scope;
  }

  @Override
  public UserAccount find(String id) {
    return domain(users.selectById(id));
  }

  @Override
  public UserAccount findVisible(String id) {
    var query = new QueryWrapper<UserEntity>().eq("id", id);
    scope.apply(query, "USER");
    return domain(users.selectOne(query));
  }

  @Override
  public void insert(UserAccount account) {
    try {
      users.insert(entity(account));
    } catch (DuplicateKeyException e) {
      throw new BusinessException(UserError.USER_USERNAME_CONFLICT, "账号已使用，不可重复或复用");
    }
  }

  @Override
  public void update(UserAccount account, long expected) {
    if (users.update(
            entity(account),
            new QueryWrapper<UserEntity>().eq("id", account.id()).eq("version", expected))
        != 1) throw new BusinessException(UserError.USER_VERSION_CONFLICT, "资料已变化，请刷新后重试");
  }

  @Override
  public PageResult<UserAccount> page(UserFilter f) {
    var q = new QueryWrapper<UserEntity>();
    scope.apply(q, "USER");
    if (f.institutionId() != null) {
      if (f.includeSubInstitutions())
        q.apply(
            "institution_id IN (WITH RECURSIVE scope(id) AS (SELECT id FROM sys_institution WHERE id={0} UNION DISTINCT SELECT c.id FROM sys_institution c JOIN scope p ON c.parent_id=p.id) SELECT id FROM scope)",
            f.institutionId());
      else q.eq("institution_id", f.institutionId());
    }
    if (f.departmentId() != null) q.eq("department_id", f.departmentId());
    if (f.directOnly()) q.isNull("department_id");
    if (f.status() != null) q.eq("status", f.status());
    if (f.keyword() != null && !f.keyword().isBlank()) {
      String keyword = f.keyword().strip();
      q.and(
          w -> {
            w.like("display_name", keyword);
            if (keyword.codePoints().allMatch(c -> c <= 127)) w.or().like("username", keyword);
          });
    }
    q.orderByDesc("updated_at").orderByAsc("id");
    var p = users.selectPage(new Page<UserEntity>(f.pageNum(), f.pageSize()), q);
    return new PageResult<>(
        p.getRecords().stream().map(this::domain).toList(),
        p.getTotal(),
        f.pageNum(),
        f.pageSize());
  }

  @Override
  public void history(UserAccount before, UserAccount after, String reason) {
    var h = new UserHistoryEntity();
    h.setId(UUID.randomUUID().toString());
    h.setUserId(after.id());
    if (before != null) {
      h.setFromInstitutionId(before.institutionId());
      h.setFromDepartmentId(before.departmentId());
    }
    h.setToInstitutionId(after.institutionId());
    h.setToDepartmentId(after.departmentId());
    h.setReason(reason);
    h.setOperatorId(after.updatedBy());
    h.setChangedAt(LocalDateTime.now(ZoneOffset.UTC));
    histories.insert(h);
  }

  @Override
  public PageResult<Map<String, Object>> history(String id, int pageNum, int pageSize) {
    var p =
        histories.selectMapsPage(
            new Page<Map<String, Object>>(pageNum, pageSize),
            new QueryWrapper<UserHistoryEntity>()
                .eq("user_id", id)
                .orderByDesc("changed_at", "id"));
    var records =
        p.getRecords().stream()
            .map(
                row -> {
                  var result = new LinkedHashMap<String, Object>(row);
                  Object time = result.get("changed_at");
                  if (time instanceof LocalDateTime value)
                    result.put("changed_at", value.toInstant(ZoneOffset.UTC).toString());
                  else if (time instanceof java.sql.Timestamp value)
                    result.put(
                        "changed_at", value.toLocalDateTime().toInstant(ZoneOffset.UTC).toString());
                  return (Map<String, Object>) result;
                })
            .toList();
    return new PageResult<>(records, p.getTotal(), pageNum, pageSize);
  }

  @Override
  public void event(UserAccount account, UserAction action, UserAccount before) {
    var event = new LinkedHashMap<String, Object>();
    String id = UUID.randomUUID().toString();
    event.put("eventId", id);
    event.put("userId", account.id());
    event.put("type", "user." + action.eventName() + ".v1");
    event.put("version", account.version());
    event.put("occurredAt", Instant.now().toString());
    if (action == UserAction.ORGANIZATION_CHANGED) {
      event.put("fromInstitutionId", before.institutionId());
      event.put("fromDepartmentId", before.departmentId());
      event.put("toInstitutionId", account.institutionId());
      event.put("toDepartmentId", account.departmentId());
    }
    events.append(id, account.id(), account.version(), json.writeValueAsString(event));
  }

  private UserAccount domain(UserEntity e) {
    if (e == null) return null;
    return new UserAccount(
        e.getId(),
        e.getUsername(),
        e.getDisplayName(),
        e.getInstitutionId(),
        e.getDepartmentId(),
        e.getEmployeeNo(),
        e.getEmail(),
        e.getPhone(),
        e.getDescription(),
        e.getStatus(),
        e.getStatusReason(),
        e.getCreatedBy(),
        e.getUpdatedBy(),
        e.getClosedAt(),
        e.getVersion(),
        e.getCreatedAt(),
        e.getUpdatedAt(),
        e.getAccessVersion());
  }

  private UserEntity entity(UserAccount a) {
    var e = new UserEntity();
    e.setId(a.id());
    e.setUsername(a.username());
    e.setDisplayName(a.displayName());
    e.setInstitutionId(a.institutionId());
    e.setDepartmentId(a.departmentId());
    e.setEmployeeNo(a.employeeNo());
    e.setEmail(a.email());
    e.setPhone(a.phone());
    e.setDescription(a.description());
    e.setStatus(a.status());
    e.setStatusReason(a.statusReason());
    e.setCreatedBy(a.createdBy());
    e.setUpdatedBy(a.updatedBy());
    e.setClosedAt(a.closedAt());
    e.setVersion(a.version());
    e.setAccessVersion(a.accessVersion());
    return e;
  }
}
