package cn.aiplatform.user.contract;

import cn.aiplatform.authorization.contract.PermissionContributor;
import cn.aiplatform.authorization.contract.PermissionDefinition;
import java.util.List;
import org.springframework.stereotype.Component;

/** 本模块业务权限权威定义；接口声明与用例复用稳定常量，不维护HTTP路径副本。 */
@Component
public final class UserPermissions implements PermissionContributor {
  /** 用户：新增。 */
  public static final String USER_CREATE = "user.create";

  /** 用户：调整。 */
  public static final String USER_ORGANIZATION_CHANGE = "user.organization.change";

  /** 用户：查看。 */
  public static final String USER_READ = "user.read";

  /** 用户：启停/生命周期。 */
  public static final String USER_STATUS = "user.status";

  /** 用户：修改。 */
  public static final String USER_UPDATE = "user.update";

  @Override
  public List<PermissionDefinition> definitions() {
    return List.of(
        new PermissionDefinition(
            USER_CREATE,
            "用户：新增",
            "user",
            "USER",
            "create",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("user.read")),
        new PermissionDefinition(
            USER_ORGANIZATION_CHANGE,
            "用户：调整",
            "user",
            "USER",
            "change",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("user.read")),
        new PermissionDefinition(
            USER_READ,
            "用户：查看",
            "user",
            "USER",
            "read",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of()),
        new PermissionDefinition(
            USER_STATUS,
            "用户：启停/生命周期",
            "user",
            "USER",
            "status",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("user.read")),
        new PermissionDefinition(
            USER_UPDATE,
            "用户：修改",
            "user",
            "USER",
            "update",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("user.read")));
  }
}
