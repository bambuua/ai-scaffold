package cn.aiplatform.authorization.internal.rbac.application;

import cn.aiplatform.authorization.contract.ActionAuthorization;
import cn.aiplatform.authorization.contract.PermissionCatalog;
import cn.aiplatform.shared.security.ActorIdentity.Subject;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 每次判定从主库读取明确授权，不缓存到Session或跨请求静态状态。 */
@Service
@Transactional(
    readOnly = true,
    isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
public class ActionAuthorizationService implements ActionAuthorization {
  /** 角色权威快照，一条SQL读取版本及多角色并集。 */
  private final RoleStore roles;

  /** 编译发行的动作定义。 */
  private final PermissionCatalog catalog;

  public ActionAuthorizationService(RoleStore roles, PermissionCatalog catalog) {
    this.roles = roles;
    this.catalog = catalog;
  }

  @Override
  public boolean allowed(Subject subject, String code) {
    var p = catalog.permissions().get(code);
    if (p == null || subject == null) return false;
    if (subject.kind().equals("BOOTSTRAP")) return true;
    var snapshot = roles.access(subject.userId());
    return grantedAndReady(p, snapshot);
  }

  /** 同一角色快照判定复用于请求与只读来源说明，避免逐权限查询数据库。 */
  static boolean grantedAndReady(
      cn.aiplatform.authorization.contract.PermissionDefinition p,
      RoleStore.AccessSnapshot snapshot) {
    if (p == null || !snapshot.permissions().contains(p.code())) return false;
    return p.dataMode()
        != cn.aiplatform.authorization.contract.PermissionDefinition.DataMode.SCOPED;
  }

  @Override
  public Set<String> permissions(Subject subject) {
    return subject.kind().equals("BOOTSTRAP")
        ? catalog.permissions().keySet()
        : roles.access(subject.userId()).permissions();
  }

  /**
   * 区分未授动作与尚未接入资源范围；不读取目标资源存在性。
   *
   * @param subject 可信主体
   * @param code 已登记动作
   * @return 安全失败码
   */
  @Override
  public cn.aiplatform.shared.error.ErrorCode denial(Subject subject, String code) {
    var p = catalog.permissions().get(code);
    if (subject != null
        && subject.kind().equals("USER")
        && p != null
        && p.dataMode()
            .equals(cn.aiplatform.authorization.contract.PermissionDefinition.DataMode.SCOPED)
        && permissions(subject).contains(code))
      return cn.aiplatform.authorization.internal.rbac.domain.RbacError.RESOURCE_SCOPE_NOT_READY;
    return cn.aiplatform.shared.error.CommonCode.FORBIDDEN;
  }

  @Override
  public void requireCurrent(String code) {
    var subject = AuthorizationActor.subject();
    if (!allowed(subject, code))
      throw new cn.aiplatform.shared.error.BusinessException(
          denial(subject, code), "无权执行该动作，或资源范围尚未就绪");
  }
}
