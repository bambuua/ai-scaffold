package cn.aiplatform.security.contract;

import cn.aiplatform.authorization.contract.PermissionContributor;
import cn.aiplatform.authorization.contract.PermissionDefinition;
import java.util.List;
import org.springframework.stereotype.Component;

/** 本模块业务权限权威定义；接口声明与用例复用稳定常量，不维护HTTP路径副本。 */
@Component
public final class SecurityPermissions implements PermissionContributor {
  /** 操作审计列表。 */
  public static final String AUDIT_READ = "audit.log.read";

  /** 操作审计详情。 */
  public static final String AUDIT_DETAIL = "audit.log.detail";

  /** 安全概览。 */
  public static final String SECURITY_OVERVIEW = "security.overview.read";

  /** 认证：绑定身份。 */
  public static final String AUTH_OIDC_BIND = "auth.oidc.bind";

  /** 认证：撤销。 */
  public static final String AUTH_OIDC_REVOKE = "auth.oidc.revoke";

  /** 认证：发放设置票据。 */
  public static final String AUTH_PASSWORD_ISSUE = "auth.password.issue";

  /** 认证：查看。 */
  public static final String AUTH_POLICY_READ = "auth.policy.read";

  /** 认证：修改。 */
  public static final String AUTH_POLICY_UPDATE = "auth.policy.update";

  /** 认证：审批通过。 */
  public static final String AUTH_REGISTRATION_APPROVE = "auth.registration.approve";

  /** 认证：查看。 */
  public static final String AUTH_REGISTRATION_READ = "auth.registration.read";

  /** 认证：拒绝申请。 */
  public static final String AUTH_REGISTRATION_REJECT = "auth.registration.reject";

  /** 认证：强退。 */
  public static final String AUTH_SESSION_FORCE = "auth.session.force";

  /** 认证：查看。 */
  public static final String AUTH_SESSION_READ = "auth.session.read";

  /** 认证：查看。 */
  public static final String AUTH_USER_READ = "auth.user.read";

  @Override
  public List<PermissionDefinition> definitions() {
    return List.of(
        readPermission(AUDIT_READ, "操作审计：查看列表", "AUDIT_LOG", "read"),
        readPermission(AUDIT_DETAIL, "操作审计：查看详情", "AUDIT_LOG", "detail"),
        readPermission(SECURITY_OVERVIEW, "基础安全：查看概览", "SECURITY_OVERVIEW", "read"),
        new PermissionDefinition(
            AUTH_OIDC_BIND,
            "认证：绑定身份",
            "auth",
            "AUTH",
            "bind",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.HIGH,
            List.of()),
        new PermissionDefinition(
            AUTH_OIDC_REVOKE,
            "认证：撤销",
            "auth",
            "AUTH",
            "revoke",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.HIGH,
            List.of()),
        new PermissionDefinition(
            AUTH_PASSWORD_ISSUE,
            "认证：发放设置票据",
            "auth",
            "AUTH",
            "issue",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.HIGH,
            List.of()),
        new PermissionDefinition(
            AUTH_POLICY_READ,
            "认证：查看",
            "auth",
            "AUTH",
            "read",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.NORMAL,
            List.of()),
        new PermissionDefinition(
            AUTH_POLICY_UPDATE,
            "认证：修改",
            "auth",
            "AUTH",
            "update",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.HIGH,
            List.of()),
        new PermissionDefinition(
            AUTH_REGISTRATION_APPROVE,
            "认证：审批通过",
            "auth",
            "AUTH",
            "approve",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.NORMAL,
            List.of()),
        new PermissionDefinition(
            AUTH_REGISTRATION_READ,
            "认证：查看",
            "auth",
            "AUTH",
            "read",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.NORMAL,
            List.of()),
        new PermissionDefinition(
            AUTH_REGISTRATION_REJECT,
            "认证：拒绝申请",
            "auth",
            "AUTH",
            "reject",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.NORMAL,
            List.of()),
        new PermissionDefinition(
            AUTH_SESSION_FORCE,
            "认证：强退",
            "auth",
            "AUTH",
            "force",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.HIGH,
            List.of()),
        new PermissionDefinition(
            AUTH_SESSION_READ,
            "认证：查看",
            "auth",
            "AUTH",
            "read",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.NORMAL,
            List.of()),
        new PermissionDefinition(
            AUTH_USER_READ,
            "认证：查看",
            "auth",
            "AUTH",
            "read",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.NORMAL,
            List.of()));
  }

  private static PermissionDefinition readPermission(
      String code, String name, String type, String action) {
    return new PermissionDefinition(
        code,
        name,
        "audit",
        type,
        action,
        PermissionDefinition.DataMode.PLATFORM,
        PermissionDefinition.Risk.NORMAL,
        List.of());
  }
}
