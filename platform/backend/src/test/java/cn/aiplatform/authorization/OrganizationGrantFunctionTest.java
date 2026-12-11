package cn.aiplatform.authorization;

import static org.assertj.core.api.Assertions.assertThat;

import cn.aiplatform.authorization.internal.organization.application.OrganizationGrants;
import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant.Coverage;
import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant.OrgType;
import cn.aiplatform.authorization.internal.scope.domain.DataScopeRule;
import cn.aiplatform.authorization.internal.scope.domain.DataScopeRule.ResourceType;
import cn.aiplatform.authorization.internal.scope.domain.DataScopeRule.ScopeKind;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/** 独立组织授权功能库，沿用真实账号与会话流程。 */
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:mysql://127.0.0.1:43316/f06_org_function_test?connectionTimeZone=UTC"
    })
class OrganizationGrantFunctionTest extends DataScopeFunctionTest {
  @Test
  void subtreeGrantFollowsOrganizationMoveWithoutCopyingRoles() throws Exception {
    var principal = createUser();
    var parent = createUser();
    var other = createUser();
    var child = institutions.move(principal.institutionId(), 1, parent.institutionId());
    String role = roles.create(unique(), "机构子树角色", null, 0).id();
    var api =
        grants.activeApis().stream()
            .filter(a -> a.method().equals("GET") && a.path().equals("/api/v1/users"))
            .findFirst()
            .orElseThrow();
    grants.save(
        role,
        roleStore.revision(),
        menus.revision(),
        Set.of(),
        Set.of(),
        Set.of(api.id()),
        "配置子树读取");
    scopes.save(
        role,
        roleStore.revision(),
        Set.of(new DataScopeRule(ResourceType.USER, ScopeKind.SELF, "", false)),
        "配置本人范围");
    var grant =
        organizationGrants.create(
            new OrganizationGrants.Target(
                OrgType.INSTITUTION, parent.institutionId(), role, Coverage.DIRECT),
            roleStore.revision(),
            "仅匹配本机构");
    var client = login(principal);
    assertThat(client.getPath("/api/v1/users").getResponse().getStatus()).isEqualTo(403);
    RbacFunctionTest.bootstrap();
    organizationGrants.update(
        grant.id(),
        grant.version(),
        roleStore.revision(),
        Coverage.SUBTREE,
        cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant.Status.ENABLED,
        "扩大到明确下级");
    assertThat(client.getPath("/api/v1/users").getResponse().getStatus()).isEqualTo(200);
    RbacFunctionTest.bootstrap();
    institutions.move(child.id(), child.version(), other.institutionId());
    assertThat(client.getPath("/api/v1/users").getResponse().getStatus()).isEqualTo(403);
  }

  /** 组织授予管理用例。 */
  @Autowired OrganizationGrants organizationGrants;

  @Test
  void inheritedRoleUsesScopedReadAndRevocationKeepsDirectSource() throws Exception {
    var account = createUser();
    String role = roles.create(unique(), "机构授权测试角色", null, 0).id();
    var api =
        grants.activeApis().stream()
            .filter(a -> a.method().equals("GET") && a.path().equals("/api/v1/users"))
            .findFirst()
            .orElseThrow();
    grants.save(
        role,
        roleStore.revision(),
        menus.revision(),
        Set.of(),
        Set.of(),
        Set.of(api.id()),
        "配置读取接口");
    var rules = Set.of(new DataScopeRule(ResourceType.USER, ScopeKind.SELF, "", false));
    scopes.save(role, roleStore.revision(), rules, "限定仅本人");
    var target =
        new OrganizationGrants.Target(
            OrgType.INSTITUTION, account.institutionId(), role, Coverage.DIRECT);
    assertThat(organizationGrants.preview(target, 1, 20).total()).isEqualTo(1);
    var grant = organizationGrants.create(target, roleStore.revision(), "机构成员自动授予");
    assertThat(roleStore.userRoles(account.id())).isEmpty();
    assertThat(roleStore.permissionSources(account.id()))
        .anyMatch(source -> "INSTITUTION".equals(source.sourceType()));
    scopes.save(role, roleStore.revision(), rules, "组织角色允许开放读取", Set.of(ResourceType.USER));
    var client = login(account);
    assertThat(client.data(client.getPath("/api/v1/users")).get("total").asLong()).isPositive();
    RbacFunctionTest.bootstrap();
    scopes.save(role, roleStore.revision(), rules, "恢复仅本人读取", Set.of());
    assertThat(client.data(client.getPath("/api/v1/users")).get("total").asLong()).isEqualTo(1);
    RbacFunctionTest.bootstrap();
    assignments.replace(account.id(), Set.of(role), roleStore.revision(), "追加直接来源");
    organizationGrants.revoke(grant.id(), grant.version(), roleStore.revision(), "撤销组织来源");
    assertThat(client.getPath("/api/v1/users").getResponse().getStatus()).isEqualTo(200);
    RbacFunctionTest.bootstrap();
    assignments.replace(account.id(), Set.of(), roleStore.revision(), "撤掉最后来源");
    assertThat(client.getPath("/api/v1/users").getResponse().getStatus()).isEqualTo(403);
  }

  @Test
  void explicitlyGrantedCustomRoleCanCreateButCannotEditOrGrant() throws Exception {
    var account = createUser();
    var role = roles.create(unique(), "可新增角色", null, 0);
    var endpoint =
        grants.activeApis().stream()
            .filter(api -> api.method().equals("POST") && api.path().equals("/api/v1/roles"))
            .findFirst()
            .orElseThrow();
    grants.save(
        role.id(),
        roleStore.revision(),
        menus.revision(),
        Set.of(),
        Set.of(),
        Set.of(endpoint.id()),
        "授予新增角色");
    assignments.replace(account.id(), Set.of(role.id()), roleStore.revision(), "分配角色维护能力");
    var client = login(account);
    var result =
        client.write(
            "POST",
            "/api/v1/roles",
            java.util.Map.of("code", unique(), "name", "自定义账号创建角色", "sortOrder", 0),
            null);
    assertThat(result.getResponse().getStatus()).isEqualTo(201);
    assertThat(
            client
                .write(
                    "PUT",
                    "/api/v1/roles/" + role.id(),
                    java.util.Map.of("name", "未授予编辑", "sortOrder", 0),
                    "\"" + role.version() + "\"")
                .getResponse()
                .getStatus())
        .isEqualTo(403);
    assertThat(
            client
                .write(
                    "PUT",
                    "/api/v1/roles/" + role.id() + "/resource-grants",
                    java.util.Map.of(),
                    null)
                .getResponse()
                .getStatus())
        .isEqualTo(403);
  }
}
