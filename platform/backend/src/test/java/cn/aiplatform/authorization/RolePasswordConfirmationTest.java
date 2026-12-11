package cn.aiplatform.authorization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import cn.aiplatform.authorization.contract.ActionAuthorization;
import cn.aiplatform.authorization.contract.ApiAuthorization;
import cn.aiplatform.authorization.contract.AuthorizationPermissions;
import cn.aiplatform.authorization.contract.PermissionCatalog;
import cn.aiplatform.authorization.contract.PermissionDefinition;
import cn.aiplatform.authorization.contract.ScopedRead;
import cn.aiplatform.security.internal.domain.PlatformIdentity;
import cn.aiplatform.security.internal.domain.PlatformPrincipal;
import cn.aiplatform.security.internal.infrastructure.web.PublishedRequestAuthorizationManager;
import cn.aiplatform.shared.security.ActorIdentity.Subject;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/** 角色治理免重复验密不改变其他操作及接口检查。 */
class RolePasswordConfirmationTest {
  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void expiredBootstrapConfirmationStillAllowsRoleWriteButNotOtherHighRiskWrite() {
    String roleCode = AuthorizationPermissions.RBAC_ROLE_PERMISSIONS;
    String unrelatedCode = "auth.session.force";
    String rolePath = "/api/v1/organization-role-grants";
    String unrelatedPath = "/api/v1/auth/online-sessions/test/force";
    var actions = mock(ActionAuthorization.class);
    var catalog = mock(PermissionCatalog.class);
    var apis = mock(ApiAuthorization.class);
    var scopes = mock(ScopedRead.class);
    var subject = new Subject("BOOTSTRAP", null);
    var identity = mock(PlatformIdentity.class);
    var principal = mock(PlatformPrincipal.class);
    when(principal.loginMethod()).thenReturn("LOCAL_PASSWORD");
    when(principal.authenticatedAt()).thenReturn(System.currentTimeMillis() - 360000);
    when(identity.actorSubject()).thenReturn(subject);
    when(identity.platform()).thenReturn(principal);
    var auth = UsernamePasswordAuthenticationToken.authenticated(identity, "", List.of());
    SecurityContextHolder.getContext().setAuthentication(auth);
    var high = mock(PermissionDefinition.class);
    when(high.risk()).thenReturn(PermissionDefinition.Risk.HIGH);
    when(catalog.permissions()).thenReturn(Map.of(roleCode, high, unrelatedCode, high));
    when(catalog.bindings())
        .thenReturn(List.of(binding(rolePath, roleCode), binding(unrelatedPath, unrelatedCode)));
    when(actions.allowed(subject, roleCode)).thenReturn(true);
    when(actions.allowed(subject, unrelatedCode)).thenReturn(true);
    when(apis.allowed(subject, "POST", rolePath)).thenReturn(true);
    when(apis.allowed(subject, "POST", unrelatedPath)).thenReturn(true);
    var manager = new PublishedRequestAuthorizationManager(actions, catalog, apis, scopes);
    manager.initialize(null);
    var roleRequest = new MockHttpServletRequest("POST", rolePath);
    var unrelatedRequest = new MockHttpServletRequest("POST", unrelatedPath);
    assertThat(
            manager.authorize(() -> auth, new RequestAuthorizationContext(roleRequest)).isGranted())
        .isTrue();
    assertThat(
            manager
                .authorize(() -> auth, new RequestAuthorizationContext(unrelatedRequest))
                .isGranted())
        .isFalse();
    assertThat(unrelatedRequest.getAttribute("authorizationDenial"))
        .isEqualTo(cn.aiplatform.security.internal.domain.AuthError.AUTH_REAUTHENTICATION_REQUIRED);
    when(apis.allowed(subject, "POST", rolePath)).thenReturn(false);
    assertThat(
            manager.authorize(() -> auth, new RequestAuthorizationContext(roleRequest)).isGranted())
        .isFalse();
  }

  private PermissionCatalog.Binding binding(String path, String code) {
    return new PermissionCatalog.Binding(
        "POST", path, code, PermissionCatalog.AccessKind.PROTECTED, "fixture", "策略验证");
  }
}
