package cn.aiplatform.systemmanagement.internal.settings.application;

import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ActionGuard;
import cn.aiplatform.systemmanagement.contract.SystemManagementPermissions;
import cn.aiplatform.systemmanagement.internal.settings.domain.DisplaySetting;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 登记配置读取与变更，共用版本检查和平台审计。 */
@Service
public class Settings {
  /** 覆写值权威存取。 */
  private final SettingStore store;

  /** 维护权限检查。 */
  private final ActionGuard actions;

  /** 公共审计。 */
  private final AuditTrail audit;

  public Settings(SettingStore store, ActionGuard actions, AuditTrail audit) {
    this.store = store;
    this.actions = actions;
    this.audit = audit;
  }

  /** 管理页所需配置及版本。 */
  public record View(
      String key,
      String label,
      String description,
      String module,
      String effectiveWhen,
      String value,
      String defaultValue,
      int maxLength,
      long version,
      LocalDateTime updatedAt,
      String updatedBy) {}

  /**
   * @return 受控配置目录
   */
  @Transactional(readOnly = true)
  public List<View> list() {
    actions.requireCurrent(SystemManagementPermissions.SETTINGS_READ);
    return views();
  }

  /**
   * @return 仅包含允许展示的公开业务键及值
   */
  @Transactional(readOnly = true)
  public Map<String, String> display() {
    return views().stream().collect(Collectors.toMap(View::key, View::value));
  }

  /**
   * @param key 已登记配置键
   * @param value 新值
   * @param reset 是否恢复发行默认值
   * @param version 原版本
   * @param reason 变更依据
   * @return 保存后的配置
   */
  @Transactional(rollbackFor = Exception.class)
  public View save(String key, String value, boolean reset, long version, String reason) {
    actions.requireCurrent(SystemManagementPermissions.SETTINGS_WRITE);
    var rule = DisplaySetting.byKey(key);
    if (reason == null || reason.strip().length() < 2 || reason.length() > 200)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "请输入2—200字变更原因");
    var old = views().stream().filter(item -> item.key().equals(key)).findFirst().orElseThrow();
    String next = reset ? rule.initial() : rule.sanitize(value);
    if (old.version() != version)
      throw new BusinessException(CommonCode.ETAG_MISMATCH, "配置已更新，请重新读取");
    if (old.value().equals(next)) return old;
    var actor = SecurityContextHolder.getContext().getAuthentication().getName();
    if (!store.save(key, next, version, actor))
      throw new BusinessException(CommonCode.ETAG_MISMATCH, "配置已更新，请重新读取");
    audit.record(
        AuditEvent.success(
            "systemmanagement",
            "SETTING_CHANGE",
            "SETTING",
            key,
            Map.of("before", old.value(), "after", next, "reason", reason.strip())));
    return views().stream().filter(item -> item.key().equals(key)).findFirst().orElseThrow();
  }

  private List<View> views() {
    var rows = store.all().stream().collect(Collectors.toMap(SettingStore.Value::key, v -> v));
    return Arrays.stream(DisplaySetting.values())
        .map(
            rule -> {
              var v = rows.get(rule.key());
              return new View(
                  rule.key(),
                  rule.label(),
                  rule.description(),
                  "平台展示",
                  "下次读取展示配置时生效",
                  v == null ? rule.initial() : v.text(),
                  rule.initial(),
                  rule.max(),
                  v == null ? 0 : v.version(),
                  v == null ? null : v.updatedAt(),
                  v == null ? null : v.updatedBy());
            })
        .toList();
  }
}
