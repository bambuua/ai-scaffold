package cn.aiplatform.security.internal.interfaces.http;

import cn.aiplatform.security.contract.SecurityPermissions;
import cn.aiplatform.security.internal.application.AuthPolicyService;
import cn.aiplatform.security.internal.application.SecuritySettings;
import cn.aiplatform.security.internal.application.port.AuthPolicyStore;
import cn.aiplatform.shared.security.ApiAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 管理注册策略与非秘密部署状态，客户端不能写入OIDC秘密。 */
@RestController
public class AuthPolicyController {
  /** 策略用例。 */
  private final AuthPolicyService policy;

  /** 只读部署状态。 */
  private final SecuritySettings settings;

  public AuthPolicyController(AuthPolicyService policy, SecuritySettings settings) {
    this.policy = policy;
    this.settings = settings;
  }

  /**
   * 读取策略及当前仓库选择。
   *
   * @return 非秘密配置
   */
  @GetMapping("/api/v1/auth/policy")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = SecurityPermissions.AUTH_POLICY_READ,
      name = "读取策略及当前仓库选择。")
  public Map<String, Object> current() {
    var value = policy.current();
    return Map.of(
        "registrationMode",
        value.registrationMode(),
        "version",
        value.version(),
        "sessionStore",
        settings.getSession().getStore(),
        "ssoEnabled",
        settings.getOidc().isEnabled());
  }

  /**
   * 原子更新注册策略。
   *
   * @param input 新模式及并发版本
   * @param request 最近重新认证上下文
   * @return 新策略
   */
  @PatchMapping("/api/v1/auth/policy")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = SecurityPermissions.AUTH_POLICY_UPDATE,
      name = "原子更新注册策略。")
  public AuthPolicyStore.Policy change(
      @Valid @RequestBody RegistrationRequests.Policy input, HttpServletRequest request) {
    RecentAuthentication.require(request);
    return policy.change(input.registrationMode(), input.version(), input.reason());
  }
}
