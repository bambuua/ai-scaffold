package cn.aiplatform.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import cn.aiplatform.organization.internal.application.command.DepartmentCommands;
import cn.aiplatform.organization.internal.application.command.InstitutionCommands;
import cn.aiplatform.organization.internal.application.model.OrganizationFilter;
import cn.aiplatform.organization.internal.application.query.OrganizationQueries;
import cn.aiplatform.organization.internal.domain.model.DepartmentFields;
import cn.aiplatform.organization.internal.domain.model.InstitutionFields;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

/** 独立验证库复现中文搜索，禁止清理用户当前预览使用的数据库。 */
@SpringBootTest
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
@org.springframework.security.test.context.support.WithMockUser(
    username = "tester",
    authorities = "ORG_ADMIN")
@EnabledIfEnvironmentVariable(named = "F01_MYSQL_TEST", matches = "true")
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:mysql://127.0.0.1:43316/f01_keyword_test?connectionTimeZone=UTC",
      "spring.datasource.username=root",
      "spring.datasource.password=f01_local_test",
      "platform.bootstrap.username=f01admin",
      "platform.bootstrap.password=f01-integration-only"
    })
class ChineseSearchIntegrationTest {
  @Autowired InstitutionCommands institutions;
  @Autowired DepartmentCommands departments;
  @Autowired OrganizationQueries queries;
  @Autowired cn.aiplatform.organization.internal.application.query.OrganizationExports exports;
  @Autowired org.springframework.test.web.servlet.MockMvc mvc;

  @Test
  void chineseAndAsciiSearchWorkForBothModelsAndEmptyChildren() {
    String prefix = "KW_" + UUID.randomUUID().toString().replace("-", "");
    var root =
        institutions.create(
            null,
            new InstitutionFields(
                prefix, "中文机构" + prefix, "BRANCH", null, null, null, null, null, 0));
    departments.create(
        root.id(), null, new DepartmentFields(prefix + "_D", "研发部门", null, null, null, 0));
    assertThat(
            queries
                .institutions(
                    new OrganizationFilter(null, null, "中文机构" + prefix, null, null, 1, 20))
                .items())
        .hasSize(1);
    assertThat(
            queries
                .institutions(new OrganizationFilter(null, null, prefix, null, null, 1, 20))
                .items())
        .hasSize(1);
    assertThat(
            queries
                .departments(new OrganizationFilter(root.id(), null, "研发", null, null, 1, 20))
                .items())
        .hasSize(1);
    assertThat(
            queries
                .institutions(new OrganizationFilter(null, root.id(), "机构", null, null, 1, 20))
                .items())
        .isEmpty();
  }

  @Test
  void subtreeDepartmentPagingAndExportShareSameScope() throws Exception {
    String prefix = "SCOPE_" + UUID.randomUUID().toString().replace("-", "");
    var root = institutions.create(null, fields(prefix + "_R", "范围根机构" + prefix));
    var child = institutions.create(root.id(), fields(prefix + "_C", "范围子机构" + prefix));
    var leaf = institutions.create(child.id(), fields(prefix + "_L", "范围孙机构" + prefix));
    var other = institutions.create(null, fields(prefix + "_O", "范围外机构" + prefix));
    departments.create(root.id(), null, dept(prefix + "_DR", "本机构部门"));
    departments.create(child.id(), null, dept(prefix + "_DC", "子机构部门"));
    departments.create(leaf.id(), null, dept(prefix + "_DL", "孙机构部门"));
    departments.create(other.id(), null, dept(prefix + "_DO", "外部部门"));
    var direct =
        queries.departments(
            new OrganizationFilter(root.id(), null, null, null, null, 1, 20, false));
    assertThat(direct.total()).isEqualTo(1);
    var first =
        queries.departments(new OrganizationFilter(root.id(), null, null, null, null, 1, 2, true));
    var second =
        queries.departments(new OrganizationFilter(root.id(), null, null, null, null, 2, 2, true));
    assertThat(first.total()).isEqualTo(3);
    assertThat(first.items()).hasSize(2);
    assertThat(second.items()).hasSize(1);
    assertThat(
            java.util.stream.Stream.concat(first.items().stream(), second.items().stream())
                .map(row -> row.institutionName())
                .toList())
        .containsExactlyInAnyOrder("范围根机构" + prefix, "范围子机构" + prefix, "范围孙机构" + prefix);
    var filtered =
        queries.departments(
            new OrganizationFilter(root.id(), null, "孙机构部门", null, null, 1, 20, true));
    assertThat(filtered.total()).isEqualTo(1);
    assertThat(filtered.items().getFirst().institutionId()).isEqualTo(leaf.id());
    assertThat(
            queries
                .departments(
                    new OrganizationFilter(child.id(), null, null, null, null, 1, 20, true))
                .total())
        .isEqualTo(2);
    var bytes =
        exports.export(
            cn.aiplatform.organization.internal.domain.model.OrganizationKind.DEPARTMENT,
            new OrganizationFilter(root.id(), null, null, null, null, 1, 20, true));
    try (var wb =
        new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(bytes))) {
      assertThat(wb.getSheet("部门").getLastRowNum()).isEqualTo(3);
      assertThat(wb.getSheet("机构").getLastRowNum()).isZero();
    }
    mvc.perform(get("/api/v1/departments").param("institutionId", root.id()).param("pageSize", "2"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(3));
    mvc.perform(
            get("/api/v1/departments")
                .param("institutionId", root.id())
                .param("includeSubInstitutions", "false"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1));
    // 上级部门候选保持单机构范围，汇总查询不能扩展部门归属约束。
    mvc.perform(
            get("/api/v1/organization-options")
                .param("kind", "DEPARTMENT")
                .param("institutionId", root.id()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1));
  }

  @Test
  void institutionSubtreeScopeKeepsPagingExportAndTreeCandidatesConsistent() throws Exception {
    String prefix = "TREE_" + UUID.randomUUID().toString().replace("-", "");
    var root = institutions.create(null, fields(prefix + "R", "树根" + prefix));
    var child = institutions.create(root.id(), fields(prefix + "C", "树子" + prefix));
    var leaf = institutions.create(child.id(), fields(prefix + "L", "树孙" + prefix));
    institutions.create(null, fields(prefix + "O", "范围外" + prefix));
    var direct =
        queries.institutions(
            new OrganizationFilter(null, root.id(), null, null, null, 1, 20, false));
    assertThat(direct.items()).extracting(row -> row.id()).containsExactly(child.id());
    var first =
        queries.institutions(new OrganizationFilter(null, root.id(), null, null, null, 1, 2, true));
    var second =
        queries.institutions(new OrganizationFilter(null, root.id(), null, null, null, 2, 2, true));
    assertThat(first.total()).isEqualTo(3);
    assertThat(first.items()).hasSize(2);
    assertThat(second.items()).hasSize(1);
    assertThat(
            java.util.stream.Stream.concat(first.items().stream(), second.items().stream())
                .map(row -> row.id())
                .toList())
        .containsExactlyInAnyOrder(root.id(), child.id(), leaf.id());
    var bytes =
        exports.export(
            cn.aiplatform.organization.internal.domain.model.OrganizationKind.INSTITUTION,
            new OrganizationFilter(null, root.id(), null, null, null, 1, 2, true));
    try (var wb =
        new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(bytes))) {
      assertThat(wb.getSheet("机构").getLastRowNum()).isEqualTo(3);
    }
    mvc.perform(get("/api/v1/institutions").param("parentId", root.id()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(3));
    // 候选接口仍按直属父节点构建树，不能将级联列表结果重复挂到每层。
    mvc.perform(
            get("/api/v1/organization-options")
                .param("kind", "INSTITUTION")
                .param("parentId", root.id()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.items[0].id").value(child.id()));
  }

  private InstitutionFields fields(String code, String name) {
    return new InstitutionFields(code, name, "BRANCH", null, null, null, null, null, 0);
  }

  private DepartmentFields dept(String code, String name) {
    return new DepartmentFields(code, name, null, null, null, 0);
  }
}
