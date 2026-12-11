package cn.aiplatform.systemmanagement.contract;

import cn.aiplatform.authorization.contract.PermissionContributor;
import cn.aiplatform.authorization.contract.PermissionDefinition;
import java.util.List;
import org.springframework.stereotype.Component;

/** F07 各管理动作由实际接口独立授予。 */
@Component
public class SystemManagementPermissions implements PermissionContributor {
  public static final String FILE_READ = "system.file.read";

  /** 文件清理失败后重新排队。 */
  public static final String FILE_CLEANUP_RETRY = "system.file.cleanup.retry";

  public static final String NOTICE_READ = "system.notice.read";
  public static final String NOTICE_WRITE = "system.notice.write";
  public static final String SETTINGS_READ = "system.settings.read";
  public static final String SETTINGS_WRITE = "system.settings.write";
  public static final String DICTIONARY_READ = "system.dictionary.read";
  public static final String DICTIONARY_WRITE = "system.dictionary.write";

  @Override
  public List<PermissionDefinition> definitions() {
    return List.of(
        define(SETTINGS_READ, "系统配置：查看", "SETTINGS", "read"),
        define(SETTINGS_WRITE, "系统配置：维护", "SETTINGS", "update"),
        define(DICTIONARY_READ, "数据字典：查看", "DICTIONARY", "read"),
        define(DICTIONARY_WRITE, "数据字典：维护", "DICTIONARY", "update"),
        define(NOTICE_READ, "通知：查看", "NOTICE", "read"),
        define(NOTICE_WRITE, "通知：维护", "NOTICE", "update"),
        define(FILE_READ, "文件：查看治理清单", "FILE", "read"),
        define(FILE_CLEANUP_RETRY, "文件：重试清理", "FILE", "retry"));
  }

  private static PermissionDefinition define(String code, String name, String type, String action) {
    return new PermissionDefinition(
        code,
        name,
        "system",
        type,
        action,
        PermissionDefinition.DataMode.PLATFORM,
        PermissionDefinition.Risk.NORMAL,
        List.of());
  }
}
