package cn.aiplatform.security.application;

import cn.aiplatform.security.application.port.BootstrapAccountStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** F01 独立部署的幂等引导账号初始化；不构建完整用户生命周期。 */
@Component
public class BootstrapInitializer implements ApplicationRunner {
  /** 仅用于引导账号哈希存取，不承担完整用户管理。 */
  private final BootstrapAccountStore users;

  /** Spring Security提供的成熟密码哈希能力。 */
  private final PasswordEncoder encoder;

  /** 首次部署的引导账号名；已有账号时不覆盖。 */
  private final String username;

  /** 仅首次初始化使用的环境输入，写库前经框架哈希，禁止记录。 */
  private final String password;

  public BootstrapInitializer(
      BootstrapAccountStore users,
      PasswordEncoder encoder,
      @Value("${platform.bootstrap.username:}") String username,
      @Value("${platform.bootstrap.password:}") String password) {
    this.users = users;
    this.encoder = encoder;
    this.username = username;
    this.password = password;
  }

  /** 已存在账号不覆盖；首次启动必须提供至少12字符的密码，日志不得输出明文。 */
  @Override
  @Transactional(rollbackFor = Exception.class)
  public void run(ApplicationArguments args) {
    if (users.count() > 0) return;
    if (username.isBlank() || password.length() < 12)
      throw new IllegalStateException("首次启动须提供引导账号和至少12字符密码");
    users.create(username, encoder.encode(password));
  }
}
