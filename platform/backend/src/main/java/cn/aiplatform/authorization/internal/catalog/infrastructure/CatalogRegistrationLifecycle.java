package cn.aiplatform.authorization.internal.catalog.infrastructure;

import cn.aiplatform.authorization.internal.resource.application.ResourceGrants;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** 校验真实MVC后登记精确接口；按钮由管理员维护，不再自动补建。 */
@Component
public class CatalogRegistrationLifecycle {
  /** 初始化检查，先于任何自动写入。 */
  private final PermissionCoverageVerifier verifier;

  /** 事务代理，避免生命周期自调用绕过事务。 */
  private final ResourceGrants registration;

  public CatalogRegistrationLifecycle(
      PermissionCoverageVerifier verifier, ResourceGrants registration) {
    this.verifier = verifier;
    this.registration = registration;
  }

  /**
   * 上下文就绪时先校验，再幂等登记。
   *
   * @param event 框架就绪事件
   */
  @EventListener
  public void initialize(ContextRefreshedEvent event) {
    verifier.verify(event);
    registration.register();
  }
}
