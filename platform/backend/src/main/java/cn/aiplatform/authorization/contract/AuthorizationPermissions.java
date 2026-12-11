package cn.aiplatform.authorization.contract;

import java.util.List;
import org.springframework.stereotype.Component;

/** 本模块业务权限权威定义；接口声明与用例复用稳定常量，不维护HTTP路径副本。 */
@Component
public final class AuthorizationPermissions implements PermissionContributor {
  /** 审计：查看。 */
  public static final String AUDIT_READ = "audit.read";

  /** 菜单：新增。 */
  public static final String MENU_CREATE = "menu.create";

  /** 菜单：删除。 */
  public static final String MENU_DELETE = "menu.delete";

  /** 菜单：调整层级。 */
  public static final String MENU_MOVE = "menu.move";

  /** 菜单：查看。 */
  public static final String MENU_READ = "menu.read";

  /** 菜单：启停/生命周期。 */
  public static final String MENU_STATUS = "menu.status";

  /** 菜单：修改。 */
  public static final String MENU_UPDATE = "menu.update";

  /** 角色权限：查看。 */
  public static final String RBAC_MEMBER_READ = "rbac.member.read";

  /** 角色权限：新增。 */
  public static final String RBAC_ROLE_CREATE = "rbac.role.create";

  /** 角色权限：删除。 */
  public static final String RBAC_ROLE_DELETE = "rbac.role.delete";

  /** 角色权限：配置权限。 */
  public static final String RBAC_ROLE_PERMISSIONS = "rbac.role.permissions";

  /** 角色权限：查看。 */
  public static final String RBAC_ROLE_READ = "rbac.role.read";

  /** 角色权限：启停/生命周期。 */
  public static final String RBAC_ROLE_STATUS = "rbac.role.status";

  /** 角色权限：修改。 */
  public static final String RBAC_ROLE_UPDATE = "rbac.role.update";

  /** 角色权限：分配角色。 */
  public static final String RBAC_USER_ROLES = "rbac.user.roles";

  @Override
  public List<PermissionDefinition> definitions() {
    return List.of(
        new PermissionDefinition(
            AUDIT_READ,
            "审计：查看",
            "audit",
            "AUDIT",
            "read",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.NORMAL,
            List.of()),
        new PermissionDefinition(
            MENU_CREATE,
            "菜单：新增",
            "menu",
            "MENU",
            "create",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.NORMAL,
            List.of("menu.read")),
        new PermissionDefinition(
            MENU_DELETE,
            "菜单：删除",
            "menu",
            "MENU",
            "delete",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.NORMAL,
            List.of("menu.read")),
        new PermissionDefinition(
            MENU_MOVE,
            "菜单：调整层级",
            "menu",
            "MENU",
            "move",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.NORMAL,
            List.of("menu.read")),
        new PermissionDefinition(
            MENU_READ,
            "菜单：查看",
            "menu",
            "MENU",
            "read",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.NORMAL,
            List.of()),
        new PermissionDefinition(
            MENU_STATUS,
            "菜单：启停/生命周期",
            "menu",
            "MENU",
            "status",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.NORMAL,
            List.of("menu.read")),
        new PermissionDefinition(
            MENU_UPDATE,
            "菜单：修改",
            "menu",
            "MENU",
            "update",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.NORMAL,
            List.of("menu.read")),
        new PermissionDefinition(
            RBAC_MEMBER_READ,
            "角色成员：查看",
            "rbac",
            "RBAC",
            "read",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.NORMAL,
            List.of()),
        new PermissionDefinition(
            RBAC_ROLE_CREATE,
            "角色权限：新增",
            "rbac",
            "RBAC",
            "create",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.HIGH,
            List.of()),
        new PermissionDefinition(
            RBAC_ROLE_DELETE,
            "角色权限：删除",
            "rbac",
            "RBAC",
            "delete",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.HIGH,
            List.of()),
        new PermissionDefinition(
            RBAC_ROLE_PERMISSIONS,
            "角色权限：配置权限",
            "rbac",
            "RBAC",
            "permissions",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.HIGH,
            List.of()),
        new PermissionDefinition(
            RBAC_ROLE_READ,
            "角色权限：查看",
            "rbac",
            "RBAC",
            "read",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.NORMAL,
            List.of()),
        new PermissionDefinition(
            RBAC_ROLE_STATUS,
            "角色权限：启停/生命周期",
            "rbac",
            "RBAC",
            "status",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.HIGH,
            List.of()),
        new PermissionDefinition(
            RBAC_ROLE_UPDATE,
            "角色权限：修改",
            "rbac",
            "RBAC",
            "update",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.HIGH,
            List.of()),
        new PermissionDefinition(
            RBAC_USER_ROLES,
            "角色权限：分配角色",
            "rbac",
            "RBAC",
            "roles",
            PermissionDefinition.DataMode.PLATFORM,
            PermissionDefinition.Risk.HIGH,
            List.of()));
  }
}
