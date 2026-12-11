package cn.aiplatform.user.internal.application;

import cn.aiplatform.user.api.UserProvisioning;
import cn.aiplatform.user.internal.domain.UserProfile;
import org.springframework.stereotype.Service;

/** 跨模块创建入口只委托已确认的用户业务规则。 */
@Service
public class UserProvisioningService implements UserProvisioning {
  /** 用户权威写用例。 */
  private final UserCommands commands;

  public UserProvisioningService(UserCommands commands) {
    this.commands = commands;
  }

  @Override
  public String create(
      String username, String name, String institutionId, String departmentId, String email) {
    return commands
        .create(
            username, institutionId, departmentId, new UserProfile(name, null, email, null, null))
        .id();
  }
}
