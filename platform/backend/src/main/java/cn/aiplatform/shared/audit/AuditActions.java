package cn.aiplatform.shared.audit;

import java.util.Map;
import java.util.Set;

/** 公共审计动作与原因契约。历史事件继续使用入库时的动作和对象编码。 */
public final class AuditActions {
  private AuditActions() {}

  /** 对输出契约已明确的操作限定摘要字段，其余历史记录使用公共安全字段集合。 */
  private static final Map<String, Set<String>> SUMMARY_FIELDS =
      Map.ofEntries(
          Map.entry("RETRY_FILE_CLEANUP", Set.of("reason")),
          Map.entry("DELETE_NOTICE", Set.of("reason", "releasedAttachments")),
          Map.entry("WITHDRAW_NOTICE", Set.of("reason")),
          Map.entry("SETTING_CHANGE", Set.of("reason")),
          Map.entry("UPLOAD_FILE", Set.of("bytes")),
          Map.entry("REPLACE_BRAND_IMAGE", Set.of("reason", "version")),
          Map.entry("RESET_BRAND_IMAGE", Set.of("reason", "version")),
          Map.entry("DICTIONARY_CHANGE", Set.of("reason", "enabled")));

  private static final Map<String, String> LABELS =
      Map.ofEntries(
          Map.entry("RETRY_FILE_CLEANUP", "重试文件清理"),
          Map.entry("VIEW_AUDIT_DETAIL", "查看审计详情"),
          Map.entry("MENU_CREATE", "新增菜单"),
          Map.entry("MENU_UPDATE", "编辑菜单"),
          Map.entry("MENU_DELETE", "删除菜单"),
          Map.entry("ROLE_CREATE", "新增角色"),
          Map.entry("ROLE_UPDATE", "编辑角色"),
          Map.entry("ROLE_DELETE", "删除角色"),
          Map.entry("ROLE_DISABLE", "停用角色"),
          Map.entry("ROLE_ENABLE", "启用角色"),
          Map.entry("RESOURCE_ACCESS_CHANGE", "调整具体资源授权"),
          Map.entry("ROLE_DATA_SCOPE_CHANGE", "调整角色数据范围"),
          Map.entry("ROLE_RESOURCE_GRANTS_CHANGE", "调整角色授权"),
          Map.entry("USER_ROLES_CHANGE", "调整用户角色"),
          Map.entry("ORG_ROLE_GRANT", "调整组织角色授权"),
          Map.entry("LOGIN_FAILURE", "登录失败"),
          Map.entry("LOGIN_SUCCESS", "登录成功"),
          Map.entry("LOGOUT", "退出登录"),
          Map.entry("LOGOUT_ALL", "退出全部会话"),
          Map.entry("PASSWORD_RESET_ISSUED", "发放密码重置链接"),
          Map.entry("PASSWORD_SETUP_ISSUED", "发放初始密码设置链接"),
          Map.entry("PASSWORD_SET", "设置密码"),
          Map.entry("PASSWORD_CHANGED", "修改密码"),
          Map.entry("POLICY_CHANGED", "调整认证策略"),
          Map.entry("REGISTRATION_APPROVED", "通过账号申请"),
          Map.entry("REGISTRATION_REJECTED", "拒绝账号申请"),
          Map.entry("REGISTRATION_SUBMITTED", "提交账号申请"),
          Map.entry("SECURITY", "安全校验拒绝"),
          Map.entry("DELETE_FILE", "删除文件"),
          Map.entry("DELETE_NOTICE", "删除通知"),
          Map.entry("DELETE_DICTIONARY_TYPE", "删除字典类型"),
          Map.entry("DELETE_DICTIONARY_ITEM", "删除字典条目"),
          Map.entry("PUBLISH_NOTICE", "发布通知"),
          Map.entry("REPLACE_BRAND_IMAGE", "更换品牌图片"),
          Map.entry("RESET_BRAND_IMAGE", "恢复默认品牌图片"),
          Map.entry("SAVE_NOTICE", "保存通知草稿"),
          Map.entry("UPLOAD_FILE", "上传文件"),
          Map.entry("WITHDRAW_NOTICE", "撤回通知"),
          Map.entry("SETTING_CHANGE", "修改系统配置"),
          Map.entry("DICTIONARY_CHANGE", "维护字典条目"),
          Map.entry("DICTIONARY_TYPE_CHANGE", "维护字典类型"),
          Map.entry("EXPORT_GENERATED", "生成组织导出文件"),
          Map.entry("IMPORT_PREVIEWED", "预检组织导入"),
          Map.entry("IMPORT_COMMITTED", "提交组织导入"),
          Map.entry("HTTP_DELETE", "删除请求被拒绝"),
          Map.entry("HTTP_GET", "查询请求被拒绝"),
          Map.entry("HTTP_POST", "提交请求被拒绝"),
          Map.entry("HTTP_PUT", "更新请求被拒绝"),
          Map.entry("HTTP_PATCH", "修改请求被拒绝"),
          Map.entry("created", "创建用户"),
          Map.entry("profile-updated", "更新用户资料"),
          Map.entry("organization-changed", "调整用户归属"),
          Map.entry("disabled", "停用用户"),
          Map.entry("enabled", "启用用户"),
          Map.entry("closed", "关闭用户"),
          Map.entry("MENU_MOVE", "调整菜单位置"),
          Map.entry("MENU_ENABLE", "启用菜单"),
          Map.entry("MENU_DISABLE", "停用菜单"),
          Map.entry("MENU_API_BINDINGS_CHANGE", "调整菜单关联接口"),
          Map.entry("PAGE_MOUNT", "挂载页面"),
          Map.entry("BUTTON_PRESENTATION", "调整按钮展示"),
          Map.entry("CATALOG_BUTTONS_REGISTER", "登记页面按钮"),
          Map.entry("ORG_ROLE_GRANT_CREATE", "新增组织角色授权"),
          Map.entry("ORG_ROLE_GRANT_UPDATE", "编辑组织角色授权"),
          Map.entry("ORG_ROLE_GRANT_REVOKE", "撤销组织角色授权"),
          Map.entry("SESSION_FORCE_LOGOUT", "强制退出会话"),
          Map.entry("OIDC_BOUND", "绑定企业登录"),
          Map.entry("OIDC_REVOKED", "解除企业登录绑定"));

  private static final Map<String, String> ORGANIZATION =
      Map.of(
          "CREATED",
          "新建",
          "UPDATED",
          "编辑",
          "MOVED",
          "调整上级",
          "ENABLED",
          "启用",
          "DISABLED",
          "停用",
          "DELETED",
          "删除");

  /** 这些操作的现行业务入口要求记录原因，旧记录可能缺失。 */
  private static final Set<String> REASON_REQUIRED =
      Set.of(
          "RETRY_FILE_CLEANUP",
          "DELETE_NOTICE",
          "DELETE_DICTIONARY_TYPE",
          "DELETE_DICTIONARY_ITEM",
          "WITHDRAW_NOTICE",
          "SETTING_CHANGE",
          "DICTIONARY_CHANGE",
          "REPLACE_BRAND_IMAGE",
          "RESET_BRAND_IMAGE",
          "ROLE_DELETE",
          "MENU_DELETE",
          "ORG_ROLE_GRANT_CREATE",
          "ORG_ROLE_GRANT_UPDATE",
          "ORG_ROLE_GRANT_REVOKE",
          "SESSION_FORCE_LOGOUT",
          "OIDC_BOUND",
          "OIDC_REVOKED",
          "POLICY_CHANGED");

  /**
   * @param action 持久化动作码
   * @param objectType 持久化对象类型
   * @return 可读操作名称，未知历史动作仍保留原码供排查
   */
  public static String label(String action, String objectType) {
    if ("INSTITUTION".equals(objectType) || "DEPARTMENT".equals(objectType)) {
      var verb = ORGANIZATION.get(action);
      if (verb != null) return verb + ("INSTITUTION".equals(objectType) ? "机构" : "部门");
    }
    return LABELS.getOrDefault(action, "未登记说明的操作");
  }

  /**
   * @param action 持久化动作码
   * @return 当前业务是否要求填写原因
   */
  public static boolean reasonRequired(String action) {
    return REASON_REQUIRED.contains(action);
  }

  /**
   * @param action 持久化动作码
   * @param field 已通过公共脱敏的摘要字段
   * @return 是否允许在该动作的详情中展示
   */
  public static boolean shows(String action, String field) {
    var fields = SUMMARY_FIELDS.get(action);
    return fields == null || fields.contains(field);
  }
}
