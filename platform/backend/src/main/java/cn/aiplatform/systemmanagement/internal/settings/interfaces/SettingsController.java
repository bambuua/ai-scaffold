package cn.aiplatform.systemmanagement.internal.settings.interfaces;

import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.SETTINGS_READ;
import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.SETTINGS_WRITE;

import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ApiAccess;
import cn.aiplatform.systemmanagement.internal.settings.application.Settings;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** 配置维护与已登录页面展示接口。 */
@RestController
public class SettingsController {
  /** 配置用例。 */
  private final Settings settings;

  public SettingsController(Settings settings) {
    this.settings = settings;
  }

  /**
   * @return 业务配置列表
   */
  @GetMapping("/api/v1/settings")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = SETTINGS_READ, name = "读取系统业务配置")
  public List<Settings.View> list() {
    return settings.list();
  }

  /**
   * @return 允许展示的应用设置
   */
  @GetMapping("/api/v1/app-display")
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "读取应用展示配置")
  public Map<String, String> display() {
    return settings.display();
  }

  /**
   * @param key 配置键
   * @param tag 原版本
   * @param input 新文本及依据
   * @return 最新配置
   */
  @PatchMapping("/api/v1/settings/{key}")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = SETTINGS_WRITE, name = "更新业务配置值")
  public Settings.View save(
      @PathVariable String key,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @RequestBody Change input) {
    return settings.save(key, input.value(), false, version(tag), input.reason());
  }

  /**
   * @param key 配置键
   * @param tag 原版本
   * @param input 恢复原因
   * @return 最新配置
   */
  @PostMapping("/api/v1/settings/{key}/reset")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = SETTINGS_WRITE, name = "恢复业务配置默认值")
  public Settings.View reset(
      @PathVariable String key,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @RequestBody Change input) {
    return settings.save(key, null, true, version(tag), input.reason());
  }

  private static long version(String tag) {
    if (tag == null) throw new BusinessException(CommonCode.ETAG_REQUIRED, "请刷新详情后再提交");
    if (!tag.matches("\"[0-9]{1,18}\""))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "If-Match版本格式无效");
    return Long.parseLong(tag.substring(1, tag.length() - 1));
  }

  /** 配置变更内容。 */
  public record Change(String value, String reason) {}
}
