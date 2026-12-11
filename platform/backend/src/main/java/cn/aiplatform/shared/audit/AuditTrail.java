package cn.aiplatform.shared.audit;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/** 统一审计能力：身份、时间、脱敏、存储及提交后日志只实现一次。 */
@Service
public class AuditTrail {
  /** 只展示明确允许的字段，不返回其他历史文本或嵌套内容。 */
  private static final Set<String> SAFE_COUNTS =
      Set.of("count", "bytes", "releasedAttachments", "version", "rows", "affectedCount");

  /** 显式凭据赋值或认证头出现在原因中时隐藏整段文本。 */
  private static final java.util.regex.Pattern SECRET_IN_REASON =
      java.util.regex.Pattern.compile(
          "(?i)\\b(?:bearer|basic)\\s+\\S+|"
              + "(?:password|passwd|token|authorization|api[_ -]?key|secret|密码|口令|令牌|密钥)\\s*[:=：]\\s*\\S+"
              + "|-----BEGIN [A-Z ]*PRIVATE KEY-----"
              + "|\\beyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+");

  /** 供读取历史记录和新写入审计共用。 */
  public static final String RESTRICTED_REASON = "原因含敏感内容，已隐藏。";

  /**
   * @param raw 已存历史摘要
   * @return 仅可公开的结构化属性
   */
  public Map<String, Object> safeSummary(String raw) {
    if (raw == null || raw.length() > MAX_DETAIL_CHARACTERS) return Map.of();
    try {
      var node = json.readTree(raw);
      if (node == null || !node.isObject()) return Map.of();
      var fields = new LinkedHashMap<String, Object>();
      for (String key : SAFE_COUNTS) {
        var value = node.get(key);
        if (value != null && value.isIntegralNumber()) fields.put(key, value.asLong());
      }
      var enabled = node.get("enabled");
      if (enabled != null && enabled.isBoolean()) fields.put("enabled", enabled.asBoolean());
      var code = node.get("code");
      if (code != null && code.isString() && code.asText().matches("[A-Z][A-Z0-9_]{0,63}"))
        fields.put("code", code.asText());
      var reason = node.get("reason");
      if (reason != null && reason.isString() && !reason.asText().isBlank()) {
        String text = reason.asText().strip();
        fields.put("reason", redactReason(text));
      }
      return fields;
    } catch (tools.jackson.core.JacksonException invalid) {
      return Map.of();
    }
  }

  /**
   * @param filter 授权且已验证的筛选条件
   * @param actors 授权调用方解析出的审计主体
   * @return 数据库分页及查询窗口
   */
  @Transactional(readOnly = true)
  public AuditSearch.Page search(AuditSearch.Filter filter, List<String> actors) {
    var page =
        mapper.search(
            new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(
                filter.pageNum(), filter.pageSize()),
            filter,
            actors);
    return new AuditSearch.Page(
        page.getRecords(),
        page.getTotal(),
        filter.pageNum(),
        filter.pageSize(),
        filter.from(),
        filter.until());
  }

  /**
   * @return 已授权检索所需的已记录模块
   */
  @Transactional(readOnly = true)
  public List<String> modules() {
    return mapper.modules();
  }

  /**
   * @param id 已授权访问的记录标识
   * @return 记录或空，调用者负责限制历史详情展示范围
   */
  @Transactional(readOnly = true)
  public AuditLogEntry detail(String id) {
    return mapper.detail(id);
  }

  /**
   * @param from UTC 开始时间
   * @param until UTC 截止时间
   * @return 固定安全事件统计
   */
  @Transactional(readOnly = true)
  public AuditSearch.Counts securityCounts(java.time.Instant from, java.time.Instant until) {
    return mapper.counts(from, until);
  }

  private static final Logger LOG = LoggerFactory.getLogger(AuditTrail.class);

  /** 单条审计摘要上限，避免把文件或整批对象误塞进审计。 */
  private static final int MAX_DETAIL_CHARACTERS = 32768;

  /** 所有业务共同遵守的敏感字段，不在各模块复制脱敏逻辑。 */
  private static final Set<String> SENSITIVE_FIELDS =
      Set.of(
          "password",
          "passwordhash",
          "secret",
          "apikey",
          "accesstoken",
          "refreshtoken",
          "previewtoken",
          "contactname",
          "contactphone",
          "phone",
          "mobile",
          "email");

  /** 公共审计表存取。 */
  private final AuditMapper mapper;

  /** 平台统一JSON能力。 */
  private final ObjectMapper json;

  /** 统一UTC时钟。 */
  private final Clock clock;

  /** 事务提交后日志事件发布。 */
  private final ApplicationEventPublisher publisher;

  public AuditTrail(
      AuditMapper mapper, ObjectMapper json, Clock clock, ApplicationEventPublisher publisher) {
    this.mapper = mapper;
    this.json = json;
    this.clock = clock;
    this.publisher = publisher;
  }

  /**
   * 与已有业务事务原子保存成功审计，禁止脱离业务事务自行提交。
   *
   * @param event 业务声明的允许审计内容
   */
  @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
  public void record(AuditEvent event) {
    save(event);
  }

  /**
   * 独立记录拒绝、失败或只读文件生成结果，不依赖已回滚的事务。
   *
   * @param event 已确定结果的事件，不能用来提前声称业务写入成功
   */
  @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
  public void recordIndependent(AuditEvent event) {
    save(event);
  }

  /**
   * 查询调用方已经授权的模块最近记录；不在此授予业务权限。
   *
   * @param module 固定模块标识，不能直接信任外部请求
   * @param objectId 可空对象ID，仍需业务边界授权
   * @param limit 最大条数，1至100
   * @return 统一只读审计记录
   */
  @Transactional(readOnly = true)
  public List<AuditLogEntry> recent(String module, String objectId, int limit) {
    if (limit < 1 || limit > 100) throw new IllegalArgumentException("审计最近条数须为1至100");
    return mapper.recent(module, objectId, limit);
  }

  private void save(AuditEvent event) {
    if (AuditActions.reasonRequired(event.action())
        && (!(event.detail().get("reason") instanceof String reason) || reason.isBlank()))
      throw new IllegalArgumentException("该审计动作必须记录原因");
    var auth = SecurityContextHolder.getContext().getAuthentication();
    String actor =
        auth == null
            ? "system"
            : auth instanceof AnonymousAuthenticationToken ? "anonymous" : auth.getName();
    JsonNode detail = json.valueToTree(event.detail());
    mask(detail);
    if (detail instanceof ObjectNode object) {
      var reason = object.get("reason");
      if (reason != null && reason.isString())
        object.put("reason", redactReason(reason.asText().strip()));
    }
    String encoded = json.writeValueAsString(detail);
    if (encoded.length() > MAX_DETAIL_CHARACTERS)
      throw new IllegalArgumentException("审计摘要超过容量，请缩小业务快照");
    var entry =
        new AuditLogEntry(
            UUID.randomUUID().toString(),
            event.module(),
            actor,
            event.action(),
            event.objectId(),
            event.objectType(),
            event.outcome().name(),
            encoded,
            MDC.get("traceId"),
            clock.instant());
    mapper.insert(entry);
    publisher.publishEvent(
        new Committed(
            entry.module(),
            entry.action(),
            entry.objectType(),
            entry.objectId(),
            entry.result(),
            actor,
            entry.traceId()));
  }

  private static String redactReason(String text) {
    if (SECRET_IN_REASON.matcher(text).find()) return RESTRICTED_REASON;
    return text.length() > 500 ? text.substring(0, 500) + "…" : text;
  }

  /** 仅按字段名递归脱敏，不在运行日志中输出任何摘要内容。 */
  private void mask(JsonNode node) {
    if (node.isObject()) {
      ObjectNode object = (ObjectNode) node;
      for (String name : new ArrayList<>(object.propertyNames())) {
        if (SENSITIVE_FIELDS.contains(name.toLowerCase(Locale.ROOT))) object.put(name, "***");
        else mask(object.get(name));
      }
    } else if (node.isArray()) node.values().forEach(this::mask);
  }

  private record Committed(
      String module,
      String action,
      String objectType,
      String objectId,
      String result,
      String actor,
      String traceId) {}

  /** 审计事务真正提交后才输出结果，不打印业务快照或异常原文。 */
  @TransactionalEventListener
  void committed(Committed event) {
    String actor = event.actor().replaceAll("[\r\n\t]", "_");
    LOG.info(
        "审计已提交 module={} action={} objectType={} objectId={} result={} actor={} traceId={}",
        event.module(),
        event.action(),
        event.objectType(),
        event.objectId(),
        event.result(),
        actor,
        event.traceId());
  }
}
