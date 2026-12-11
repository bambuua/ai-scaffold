package cn.aiplatform.security.internal.auditing.application;

import static cn.aiplatform.security.contract.SecurityPermissions.AUDIT_DETAIL;
import static cn.aiplatform.security.contract.SecurityPermissions.AUDIT_READ;
import static cn.aiplatform.security.contract.SecurityPermissions.SECURITY_OVERVIEW;

import cn.aiplatform.security.internal.application.AuthPolicyService;
import cn.aiplatform.security.internal.application.SecuritySettings;
import cn.aiplatform.shared.audit.AuditActions;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditSearch;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ActionGuard;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 平台审计查询及基础安全概览的授权边界。 */
@Service
public class AuditAdministration {
  private static final Duration DEFAULT_WINDOW = Duration.ofDays(1);
  private static final Duration MAX_WINDOW = Duration.ofDays(31);

  /** 现有唯一审计查询与写入入口。 */
  private final AuditTrail audit;

  /** 平台精确授权对应的业务动作。 */
  private final ActionGuard guard;

  /** 认证策略使用 F03 权威配置。 */
  private final AuthPolicyService policy;

  /** 只读会话和企业认证配置。 */
  private final SecuritySettings settings;

  /** 服务器 UTC 时钟。 */
  private final Clock clock;

  /** 查询主体绑定的登录账号，历史主体无法解析时保留原标识。 */
  private final AuditActorDirectory actors;

  /**
   * @param audit 公共审计服务
   * @param guard 权限验证入口
   * @param policy 注册策略权威
   * @param settings 生效的部署配置
   * @param clock 服务器 UTC 时钟
   * @param actors 登录账号查询
   */
  public AuditAdministration(
      AuditTrail audit,
      ActionGuard guard,
      AuthPolicyService policy,
      SecuritySettings settings,
      Clock clock,
      AuditActorDirectory actors) {
    this.audit = audit;
    this.guard = guard;
    this.policy = policy;
    this.settings = settings;
    this.clock = clock;
    this.actors = actors;
  }

  /** 仅公开经过结构化筛选的详情摘要。 */
  public record Detail(
      String id,
      String module,
      String actor,
      String actorAccount,
      String action,
      String actionLabel,
      String objectId,
      String objectType,
      String result,
      String traceId,
      Instant occurredAt,
      Map<String, Object> summary,
      ReasonType reasonType,
      boolean summaryRestricted) {}

  /** 区分业务说明、已隐藏原因及早期记录缺项。 */
  public enum ReasonType {
    PROVIDED,
    RESTRICTED,
    REQUIRED_NOT_RECORDED,
    NOT_RECORDED
  }

  /** 非秘密的认证状态和固定时间窗口计数。 */
  public record Overview(
      Instant asOf,
      Instant from,
      String sessionStore,
      String registrationMode,
      boolean oidcEnabled,
      AuditSearch.Counts events) {}

  /** 分页附带当前页可解析账号与模块选项。 */
  public record Listing(
      List<AuditSearch.Row> items,
      long total,
      int pageNum,
      int pageSize,
      Instant from,
      Instant until,
      Map<String, String> actorAccounts,
      Map<String, String> actionLabels,
      List<String> modules) {}

  /**
   * @param filter 组合筛选及原时间窗
   * @return 当前查询分页
   */
  public Listing list(AuditSearch.Filter filter) {
    guard.requireCurrent(AUDIT_READ);
    Instant now = clock.instant();
    Instant until = filter.until() == null ? now : filter.until();
    Instant from = filter.from() == null ? until.minus(DEFAULT_WINDOW) : filter.from();
    if (!from.isBefore(until)
        || until.isAfter(now)
        || Duration.between(from, until).compareTo(MAX_WINDOW) > 0
        || filter.pageNum() < 1
        || filter.pageSize() < 1
        || filter.pageSize() > 100)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "请检查查询时间或分页，时间跨度最多31天");
    String actor = clean(filter.actor(), 128);
    var matchingActors = new ArrayList<String>();
    if (actor != null) {
      matchingActors.add(actor);
      if (!actor.startsWith("AUTH:"))
        actors.ids(actor).forEach(id -> matchingActors.add("AUTH:" + id));
    }
    var page =
        audit.search(
            new AuditSearch.Filter(
                from,
                until,
                filter.category(),
                clean(filter.module(), 64),
                filter.result(),
                actor,
                clean(filter.objectId(), 128),
                clean(filter.traceId(), 64),
                filter.pageNum(),
                filter.pageSize()),
            matchingActors);
    return new Listing(
        page.items(),
        page.total(),
        page.pageNum(),
        page.pageSize(),
        page.from(),
        page.until(),
        actorAccounts(page.items().stream().map(AuditSearch.Row::actor).toList()),
        page.items().stream()
            .collect(
                java.util.stream.Collectors.toMap(
                    AuditSearch.Row::id,
                    row -> AuditActions.label(row.action(), row.objectType()))),
        audit.modules());
  }

  /**
   * @param id 稳定审计 ID
   * @return 脱敏后的审计详情
   */
  @Transactional(rollbackFor = Exception.class)
  public Detail detail(String id) {
    guard.requireCurrent(AUDIT_DETAIL);
    var result = audit.detail(id);
    if (result == null) throw new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "审计记录不存在");
    var summary = audit.safeSummary(result.detail());
    if (!summary.isEmpty())
      summary.keySet().removeIf(field -> !AuditActions.shows(result.action(), field));
    audit.record(AuditEvent.success("audit", "VIEW_AUDIT_DETAIL", "AUDIT_LOG", id, Map.of()));
    return new Detail(
        result.id(),
        result.module(),
        result.actor(),
        actorAccounts(List.of(result.actor())).get(result.actor()),
        result.action(),
        AuditActions.label(result.action(), result.objectType()),
        result.objectId(),
        result.objectType(),
        result.result(),
        result.traceId(),
        result.occurredAt(),
        summary,
        reasonType(result.action(), summary.get("reason")),
        result.detail() != null && !result.detail().equals("{}"));
  }

  private static ReasonType reasonType(String action, Object reason) {
    if (AuditTrail.RESTRICTED_REASON.equals(reason)) return ReasonType.RESTRICTED;
    if (reason != null) return ReasonType.PROVIDED;
    return AuditActions.reasonRequired(action)
        ? ReasonType.REQUIRED_NOT_RECORDED
        : ReasonType.NOT_RECORDED;
  }

  private Map<String, String> actorAccounts(List<String> subjects) {
    var ids =
        subjects.stream()
            .filter(subject -> subject.startsWith("AUTH:"))
            .map(subject -> subject.substring(5))
            .filter(id -> id.matches("[0-9a-fA-F-]{36}"))
            .distinct()
            .toList();
    if (ids.isEmpty()) return Map.of();
    var accounts = new HashMap<String, String>();
    for (var account : actors.accounts(ids)) {
      if (account.username() != null) accounts.put("AUTH:" + account.id(), account.username());
    }
    return accounts;
  }

  /**
   * @return F03 生效策略与近 24 小时实际事件计数
   */
  public Overview overview() {
    guard.requireCurrent(SECURITY_OVERVIEW);
    var until = clock.instant();
    var from = until.minus(DEFAULT_WINDOW);
    return new Overview(
        until,
        from,
        settings.getSession().getStore().name(),
        policy.current().registrationMode().name(),
        settings.getOidc().isEnabled(),
        audit.securityCounts(from, until));
  }

  private static String clean(String value, int limit) {
    if (value == null || value.isBlank()) return null;
    String cleaned = value.strip();
    if (cleaned.length() > limit || cleaned.codePoints().anyMatch(Character::isISOControl))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "审计筛选字段无效");
    return cleaned;
  }
}
