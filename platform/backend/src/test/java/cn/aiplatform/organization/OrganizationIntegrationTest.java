package cn.aiplatform.organization;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import cn.aiplatform.organization.internal.application.command.*;
import cn.aiplatform.organization.internal.application.model.*;
import cn.aiplatform.organization.internal.application.port.OrganizationWorkbook;
import cn.aiplatform.organization.internal.application.query.*;
import cn.aiplatform.organization.internal.domain.model.*;
import cn.aiplatform.shared.error.BusinessException;
import java.util.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@org.junit.jupiter.api.extension.ExtendWith(
    org.springframework.boot.test.system.OutputCaptureExtension.class)
@org.springframework.context.annotation.Import(
    OrganizationIntegrationTest.CheckedFailureConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "F01_MYSQL_TEST", matches = "true")
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:mysql://127.0.0.1:43316/f01_verification_test?connectionTimeZone=UTC",
      "spring.datasource.username=root",
      "spring.datasource.password=f01_local_test",
      "platform.bootstrap.username=f01admin",
      "platform.bootstrap.password=f01-integration-only"
    })
@WithMockUser(username = "tester", authorities = "ORG_ADMIN")
class OrganizationIntegrationTest {
  @Autowired InstitutionCommands institutions;
  @Autowired DepartmentCommands departments;
  @Autowired OrganizationQueries queries;
  @Autowired OrganizationImports imports;
  @Autowired OrganizationExports exports;
  @Autowired OrganizationImpact impact;
  @Autowired OrganizationWorkbook workbook;
  @Autowired JdbcTemplate jdbc;
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;

  /** 仅清理专用测试库，并在同一连接恢复外键检查，避免误操作开发数据。 */
  @BeforeEach
  void reset() {
    jdbc.execute(
        (ConnectionCallback<Void>)
            c -> {
              if (!"f01_verification_test".equals(c.getCatalog()))
                throw new IllegalStateException("禁止清理非测试库");
              try (var s = c.createStatement()) {
                s.execute("SET FOREIGN_KEY_CHECKS=0");
                try {
                  for (String table :
                      List.of(
                          "sys_org_import_job",
                          "sys_org_reference",
                          "sys_audit_log",
                          "sys_outbox",
                          "sys_department",
                          "sys_institution",
                          "sys_org_code_tombstone")) s.execute("TRUNCATE TABLE " + table);
                } finally {
                  s.execute("SET FOREIGN_KEY_CHECKS=1");
                }
                s.execute("UPDATE org_tree_lock SET revision=0 WHERE id=1");
                s.execute(
                    "UPDATE sys_org_module_state SET state='NOT_INSTALLED',schema_version='F01_ONLY_V3' WHERE module_name<>'identity'");
                s.execute(
                    "UPDATE sys_org_module_state SET state='INSTALLED',schema_version='F02_V1' WHERE module_name='identity'");
              }
              return null;
            });
  }

  private InstitutionFields fields(String code, String name) {
    return new InstitutionFields(code, name, "HEADQUARTERS", null, null, null, null, null, 0);
  }

  private DepartmentFields dept(String code, String name) {
    return new DepartmentFields(code, name, "TECHNOLOGY", null, null, 0);
  }

  @Test
  void fullLifecycleAndCodeTombstone() {
    var root = institutions.create(null, fields("root", "总机构"));
    assertThat(root.fields().code()).isEqualTo("ROOT");
    var disabled = institutions.disable(root.id(), 1);
    assertThat(disabled.status()).isEqualTo(OrganizationStatus.DISABLED);
    var enabled = institutions.enable(root.id(), disabled.version());
    institutions.delete(root.id(), enabled.version());
    assertThatThrownBy(() -> institutions.create(null, fields("root", "新机构")))
        .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_institution", Integer.class)).isZero();
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_audit_log WHERE result='SUCCESS'", Integer.class))
        .isEqualTo(4);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_outbox", Integer.class)).isEqualTo(4);
  }

  @Test
  void parentDependenciesAndHistoricalReferences() {
    var root = institutions.create(null, fields("HQ", "总机构"));
    var child = institutions.create(root.id(), fields("SUB", "子机构"));
    assertThat(impact.inspect("INSTITUTION", root.id(), "disable").canProceed()).isFalse();
    assertThatThrownBy(() -> institutions.disable(root.id(), 1))
        .isInstanceOf(BusinessException.class);
    institutions.disable(child.id(), 1);
    jdbc.update(
        "INSERT INTO sys_org_reference(id,source_module,object_kind,object_id,active) VALUES(?,?,?,?,FALSE)",
        UUID.randomUUID().toString(),
        "asset",
        "INSTITUTION",
        child.id());
    assertThatThrownBy(() -> institutions.delete(child.id(), 2))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void unknownSourceBlocksDestructiveOperations() {
    var root = institutions.create(null, fields("HQ", "总机构"));
    jdbc.update("UPDATE sys_org_module_state SET state='UNKNOWN' WHERE module_name='asset'");
    assertThat(impact.inspect("INSTITUTION", root.id(), "disable").unknown()).contains("asset");
    assertThatThrownBy(() -> institutions.disable(root.id(), 1))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void departmentMustRemainInInstitutionAndAncestorsActive() {
    var a = institutions.create(null, fields("A", "机构A"));
    var b = institutions.create(null, fields("B", "机构B"));
    var parent = departments.create(a.id(), null, dept("P", "父部门"));
    assertThatThrownBy(() -> departments.create(b.id(), parent.id(), dept("X", "跨机构")))
        .isInstanceOf(BusinessException.class);
    var child = departments.create(a.id(), parent.id(), dept("C", "子部门"));
    assertThatThrownBy(() -> departments.move(parent.id(), 1, child.id()))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> departments.disable(parent.id(), 1))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> departments.update(child.id(), 99, dept("C", "新名字")))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void concurrentMovesCannotProduceCycle() throws Exception {
    var a = institutions.create(null, fields("A", "机构A"));
    var b = institutions.create(null, fields("B", "机构B"));
    var gate = new java.util.concurrent.CountDownLatch(1);
    try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
      var one =
          pool.submit(
              () -> {
                gate.await();
                try {
                  institutions.move(a.id(), 1, b.id());
                  return true;
                } catch (BusinessException e) {
                  return false;
                }
              });
      var two =
          pool.submit(
              () -> {
                gate.await();
                try {
                  institutions.move(b.id(), 1, a.id());
                  return true;
                } catch (BusinessException e) {
                  return false;
                }
              });
      gate.countDown();
      assertThat((one.get() ? 1 : 0) + (two.get() ? 1 : 0)).isEqualTo(1);
    }
  }

  @Test
  void apiSecurityValidationPatchAndEtag() throws Exception {
    mvc.perform(get("/api/v1/institutions").with(anonymous()))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    mvc.perform(get("/api/v1/institutions").with(user("reader").authorities(() -> "READ_ONLY")))
        .andExpect(status().isForbidden());
    mvc.perform(post("/api/v1/institutions").contentType("application/json").content("{}"))
        .andExpect(status().isForbidden());
    var response =
        mvc.perform(
                post("/api/v1/institutions")
                    .with(csrf())
                    .contentType("application/json")
                    .content("{\"code\":\"API\",\"name\":\"机构\",\"typeCode\":\"HEADQUARTERS\"}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse();
    String id = json.readTree(response.getContentAsString()).get("data").get("id").asText();
    mvc.perform(
            patch("/api/v1/institutions/" + id)
                .with(csrf())
                .contentType("application/json")
                .content("{\"version\":1,\"name\":\"新名称\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.version").value(2));
    mvc.perform(delete("/api/v1/institutions/" + id).with(csrf()))
        .andExpect(status().isPreconditionRequired());
    mvc.perform(delete("/api/v1/institutions/" + id).with(csrf()).header("If-Match", "\"1\""))
        .andExpect(status().isPreconditionFailed());
    mvc.perform(delete("/api/v1/institutions/" + id).with(csrf()).header("If-Match", "\"2\""))
        .andExpect(status().isNoContent())
        .andExpect(content().string(""));
  }

  @Test
  void importPreviewCommitAndRepeatAreAtomic() throws Exception {
    byte[] bytes = sampleWorkbook(false);
    var preview = imports.preview(bytes, "tester");
    assertThat(preview.errors()).isEmpty();
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_institution", Integer.class)).isZero();
    assertThat(imports.commit(preview.id(), preview.previewToken(), "tester").status())
        .isEqualTo("COMMITTED");
    imports.commit(preview.id(), preview.previewToken(), "tester");
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_institution", Integer.class))
        .isEqualTo(2);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_department", Integer.class))
        .isEqualTo(1);
    assertThatThrownBy(() -> imports.get(preview.id(), "other"))
        .isInstanceOf(BusinessException.class);
    assertThat(exports.export()).isNotEmpty();
  }

  @Test
  void importRejectsCyclesAndStaleRevision() throws Exception {
    var invalid = imports.preview(sampleWorkbook(true), "tester");
    assertThat(invalid.errors()).isNotEmpty();
    assertThatThrownBy(() -> imports.commit(invalid.id(), invalid.previewToken(), "tester"))
        .isInstanceOf(BusinessException.class);
    var ready = imports.preview(sampleWorkbook(false), "tester");
    institutions.create(null, fields("OUTSIDE", "外部变更"));
    assertThatThrownBy(() -> imports.commit(ready.id(), ready.previewToken(), "tester"))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("变化");
  }

  @Test
  void paginationUsesPageSizeAndTotalWithDatabaseOffset() throws Exception {
    institutions.create(null, fields("A", "机构A"));
    institutions.create(null, fields("B", "机构B"));
    institutions.create(null, fields("C", "机构C"));
    var first = queries.institutions(new OrganizationFilter(null, null, null, null, null, 1, 2));
    var second = queries.institutions(new OrganizationFilter(null, null, null, null, null, 2, 2));
    assertThat(first.total()).isEqualTo(3);
    assertThat(first.items()).extracting(OrganizationView::code).containsExactly("A", "B");
    assertThat(second.items()).extracting(OrganizationView::code).containsExactly("C");
    assertThat(second.pageNum()).isEqualTo(2);
    assertThat(second.pageSize()).isEqualTo(2);
    assertThat(
            queries
                .institutions(new OrganizationFilter(null, null, null, null, null, 5, 2))
                .items())
        .isEmpty();
    var filtered = queries.institutions(new OrganizationFilter(null, null, "A", null, null, 1, 2));
    assertThat(filtered.total()).isEqualTo(1);
    assertThat(filtered.items()).extracting(OrganizationView::code).containsExactly("A");
    for (int[] invalid : new int[][] {{0, 20}, {1, 0}, {1, 101}}) {
      assertThatThrownBy(
              () ->
                  queries.institutions(
                      new OrganizationFilter(null, null, null, null, null, invalid[0], invalid[1])))
          .isInstanceOf(BusinessException.class);
    }
    mvc.perform(get("/api/v1/institutions").param("pageNum", "2").param("pageSize", "2"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(3))
        .andExpect(jsonPath("$.data.pageNum").value(2))
        .andExpect(jsonPath("$.data.items[0].code").value("C"));
  }

  @Test
  void requestAndCommittedBusinessLogsAreWritten(
      org.springframework.boot.test.system.CapturedOutput output) throws Exception {
    var result =
        mvc.perform(get("/api/v1/institutions").param("pageSize", "0"))
            .andExpect(status().isBadRequest())
            .andReturn();
    var traceId = result.getResponse().getHeader("X-Trace-Id");
    assertThat(traceId).isNotBlank();
    institutions.create(null, fields("LOG_TEST", "日志验证"));
    assertThat(output.getOut()).contains("请求完成", "请求失败 code=", "审计已提交", traceId);
    assertThat(java.nio.file.Files.readString(java.nio.file.Path.of("logs/application.log")))
        .contains(traceId, "审计已提交");
    assertThat(
            jdbc.queryForObject(
                "SELECT detail FROM sys_audit_log WHERE result='REJECTED' LIMIT 1", String.class))
        .contains("VALIDATION_ERROR");
  }

  @Autowired org.springframework.transaction.PlatformTransactionManager transactions;

  @Test
  void rolledBackMutationDoesNotProduceCommittedLog(
      org.springframework.boot.test.system.CapturedOutput output) {
    assertThatThrownBy(
            () ->
                new org.springframework.transaction.support.TransactionTemplate(transactions)
                    .executeWithoutResult(
                        status -> {
                          institutions.create(null, fields("ROLLBACK_LOG", "回滚日志验证"));
                          throw new IllegalStateException("模拟外层事务失败");
                        }))
        .isInstanceOf(IllegalStateException.class);
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_institution WHERE code='ROLLBACK_LOG'", Integer.class))
        .isZero();
    assertThat(output.getOut()).doesNotContain("审计已提交");
  }

  @Test
  void departmentPaginationCountsOnlySelectedInstitution() throws Exception {
    var first = institutions.create(null, fields("FIRST", "第一机构"));
    var other = institutions.create(null, fields("OTHER", "另一机构"));
    departments.create(first.id(), null, dept("D1", "部门一"));
    departments.create(first.id(), null, dept("D2", "部门二"));
    departments.create(other.id(), null, dept("D3", "其他机构部门"));
    mvc.perform(
            get("/api/v1/departments")
                .param("institutionId", first.id())
                .param("pageNum", "2")
                .param("pageSize", "1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(2))
        .andExpect(jsonPath("$.data.items.length()").value(1))
        .andExpect(jsonPath("$.data.items[0].institutionId").value(first.id()));
  }

  @Test
  void independentCreateContractsRejectUnknownFieldsAndNumericTruncation() throws Exception {
    mvc.perform(
            post("/api/v1/institutions")
                .with(csrf())
                .contentType("application/json")
                .content(
                    "{\"code\":\"BAD\",\"name\":\"错误请求\",\"typeCode\":\"BRANCH\",\"institutionId\":null}"))
        .andExpect(status().isBadRequest());
    var root = institutions.create(null, fields("HTTP_ROOT", "边界机构"));
    var department = new java.util.LinkedHashMap<String, Object>();
    department.put("code", "HTTP_DEPT");
    department.put("name", "边界部门");
    department.put("institutionId", root.id());
    department.put("shortName", "不允许的机构专属字段");
    mvc.perform(
            post("/api/v1/departments")
                .with(csrf())
                .contentType("application/json")
                .content(json.writeValueAsBytes(department)))
        .andExpect(status().isBadRequest());
    department.remove("shortName");
    mvc.perform(
            post("/api/v1/departments")
                .with(csrf())
                .contentType("application/json")
                .content(json.writeValueAsBytes(department)))
        .andExpect(status().isCreated());
    for (String patch :
        List.of(
            "{\"version\":1.5,\"name\":\"错误版本\"}",
            "{\"version\":1,\"sortOrder\":4294967296}",
            "{\"version\":1,\"sortOrder\":1.5}")) {
      mvc.perform(
              patch("/api/v1/institutions/" + root.id())
                  .with(csrf())
                  .contentType("application/json")
                  .content(patch))
          .andExpect(status().isBadRequest());
    }
    mvc.perform(
            post("/api/v1/institutions/" + root.id() + "/enable")
                .with(csrf())
                .contentType("application/json")
                .content("{\"version\":1.5}"))
        .andExpect(status().isBadRequest());
    mvc.perform(get("/api/v1/institutions").param("pageNum", "abc"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    assertThat(queries.institution(root.id()).version()).isEqualTo(1);
    assertThatThrownBy(() -> departments.create(null, null, dept("NO_OWNER", "无所属机构")))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("所属机构");
  }

  @Test
  void stateChangePersistsReasonWithBusinessAudit() throws Exception {
    var root = institutions.create(null, fields("REASON", "原因验证"));
    mvc.perform(
            post("/api/v1/institutions/" + root.id() + "/disable")
                .with(csrf())
                .contentType("application/json")
                .content("{\"version\":1,\"reason\":\"  组织调整  \"}"))
        .andExpect(status().isOk());
    String detail =
        jdbc.queryForObject(
            "SELECT detail FROM sys_audit_log WHERE object_id=? AND action='DISABLED'",
            String.class,
            root.id());
    assertThat(json.readTree(detail).get("reason").asText()).isEqualTo("组织调整");
  }

  @Autowired CheckedFailureWriter checkedFailure;

  @Test
  void checkedExceptionRollsBackDataCodeAuditAndOutbox(
      org.springframework.boot.test.system.CapturedOutput output) {
    assertThat(org.springframework.aop.support.AopUtils.isAopProxy(checkedFailure)).isTrue();
    assertThatThrownBy(() -> checkedFailure.createThenFail())
        .isInstanceOf(java.io.IOException.class);
    for (String table :
        List.of("sys_institution", "sys_org_code_tombstone", "sys_audit_log", "sys_outbox")) {
      assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class))
          .as(table)
          .isZero();
    }
    assertThat(output.getOut()).doesNotContain("审计已提交");
  }

  /** 测试专用受检异常注入点；必须通过Spring代理进入真实事务。 */
  static class CheckedFailureWriter {
    private final InstitutionCommands commands;

    CheckedFailureWriter(InstitutionCommands commands) {
      this.commands = commands;
    }

    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public void createThenFail() throws java.io.IOException {
      commands.create(
          null,
          new InstitutionFields(
              "CHECKED_FAILURE", "受检异常验证", "BRANCH", null, null, null, null, null, 0));
      throw new java.io.IOException("模拟受检异常");
    }
  }

  @org.springframework.boot.test.context.TestConfiguration(proxyBeanMethods = false)
  static class CheckedFailureConfiguration {
    @org.springframework.context.annotation.Bean
    CheckedFailureWriter checkedFailureWriter(InstitutionCommands commands) {
      return new CheckedFailureWriter(commands);
    }
  }

  @Test
  void workbookRejectsUnknownVersionFormulaOutsideColumnsAndSparseOversize() throws Exception {
    for (int scenario = 0; scenario < 3; scenario++) {
      try (var wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(exports.template()));
          var out = new java.io.ByteArrayOutputStream()) {
        if (scenario == 0) wb.getSheet("说明").getRow(0).getCell(0).setCellValue("模板版本999；");
        if (scenario == 1) wb.getSheet("机构").createRow(1).createCell(20).setCellFormula("1+1");
        if (scenario == 2) wb.getSheet("机构").createRow(10001).createCell(0).setCellValue("EXCESS");
        wb.write(out);
        assertThatThrownBy(() -> workbook.parse(out.toByteArray()))
            .isInstanceOf(BusinessException.class);
      }
    }
  }

  @Test
  void protocolErrorsKeepHttpSemanticsAndHealthDoesNotExposeDetails() throws Exception {
    mvc.perform(get("/api/v1/unknown-resource"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    mvc.perform(
            put("/api/v1/institutions").with(csrf()).contentType("application/json").content("{}"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    mvc.perform(
            post("/api/v1/institutions").with(csrf()).contentType("text/plain").content("invalid"))
        .andExpect(status().isUnsupportedMediaType());
    mvc.perform(get("/actuator/health/readiness").with(anonymous()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"))
        .andExpect(jsonPath("$.components").doesNotExist());
    mvc.perform(get("/actuator/env").with(anonymous())).andExpect(status().isUnauthorized());
  }

  @Autowired cn.aiplatform.organization.internal.application.command.ImportJobCleanup importCleanup;

  @Test
  void transferAuditIsAtomicAndCompletedTaskDoesNotRetainUploadRows() throws Exception {
    var preview = imports.preview(sampleWorkbook(false), "tester");
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_audit_log WHERE action='IMPORT_PREVIEWED' AND object_id=?",
                Integer.class,
                preview.id()))
        .isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "SELECT file_sha256 FROM sys_org_import_job WHERE id=?",
                String.class,
                preview.id()))
        .matches("[a-f0-9]{64}");
    imports.commit(preview.id(), preview.previewToken(), "tester");
    assertThat(
            jdbc.queryForObject(
                "SELECT payload FROM sys_org_import_job WHERE id=?", String.class, preview.id()))
        .isEqualTo("[]");
    assertThat(imports.get(preview.id(), "tester").rowCount()).isEqualTo(3);
    assertThat(imports.commit(preview.id(), preview.previewToken(), "tester").rowCount())
        .isEqualTo(3);
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_audit_log WHERE action='IMPORT_COMMITTED' AND object_id=?",
                Integer.class,
                preview.id()))
        .isEqualTo(1);
    exports.export();
    String detail =
        jdbc.queryForObject(
            "SELECT detail FROM sys_audit_log WHERE action='EXPORT_GENERATED' LIMIT 1",
            String.class);
    assertThat(json.readTree(detail).get("institutionCount").asInt()).isEqualTo(2);
    assertThat(json.readTree(detail).get("departmentCount").asInt()).isEqualTo(1);
  }

  @Test
  void cleanupRemovesOnlyExpiredTemporaryTasksAndKeepsBusinessAudit() throws Exception {
    var committed = imports.preview(sampleWorkbook(false), "tester");
    imports.commit(committed.id(), committed.previewToken(), "tester");
    var expired = imports.preview(sampleWorkbook(false), "tester");
    var fresh = imports.preview(sampleWorkbook(false), "tester");
    jdbc.update(
        "UPDATE sys_org_import_job SET expires_at='2020-01-01 00:00:00' WHERE id=?", expired.id());
    jdbc.update(
        "UPDATE sys_org_import_job SET committed_at='2020-01-01 00:00:00' WHERE id=?",
        committed.id());
    int auditCount = jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log", Integer.class);
    assertThat(importCleanup.clean()).isEqualTo(2);
    assertThat(imports.get(fresh.id(), "tester").id()).isEqualTo(fresh.id());
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log", Integer.class))
        .isEqualTo(auditCount);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_institution", Integer.class))
        .isEqualTo(2);
    assertThat(importCleanup.clean()).isZero();
  }

  @Autowired cn.aiplatform.shared.audit.AuditTrail unifiedAudit;

  @Test
  void commonAuditSupportsOtherModulesAndCentralRedaction() throws Exception {
    new org.springframework.transaction.support.TransactionTemplate(transactions)
        .executeWithoutResult(
            status ->
                unifiedAudit.record(
                    cn.aiplatform.shared.audit.AuditEvent.success(
                        "asset",
                        "ASSET_UPDATED",
                        "ASSET",
                        "asset-test",
                        Map.of(
                            "password",
                            "sensitive-password",
                            "nested",
                            Map.of("contactPhone", "010-88888888"),
                            "code",
                            "VISIBLE_CODE"))));
    var entries = unifiedAudit.recent("asset", "asset-test", 10);
    assertThat(entries).hasSize(1);
    assertThat(entries.getFirst().actor()).isEqualTo("tester");
    assertThat(entries.getFirst().detail())
        .contains("VISIBLE_CODE", "***")
        .doesNotContain("sensitive-password", "010-88888888");
    assertThat(unifiedAudit.recent("organization", "asset-test", 10)).isEmpty();
    assertThatThrownBy(
            () ->
                unifiedAudit.record(
                    cn.aiplatform.shared.audit.AuditEvent.success(
                        "asset", "NO_TX", "ASSET", "x", Map.of())))
        .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
  }

  @Test
  void filteredExportKeepsReferenceCodesWithoutExportingExtraRows() throws Exception {
    var parent = institutions.create(null, fields("EXPORT_PARENT", "导出父机构"));
    institutions.create(parent.id(), fields("EXPORT_CHILD", "导出子机构"));
    byte[] result =
        exports.export(
            OrganizationKind.INSTITUTION,
            new OrganizationFilter(null, null, "EXPORT_CHILD", null, null, 1, 20));
    try (var wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(result))) {
      assertThat(wb.getSheet("机构").getLastRowNum()).isEqualTo(1);
      assertThat(wb.getSheet("机构").getRow(1).getCell(0).getStringCellValue())
          .isEqualTo("EXPORT_CHILD");
      assertThat(wb.getSheet("机构").getRow(1).getCell(2).getStringCellValue()).isEmpty();
      assertThat(wb.getSheet("机构").getRow(1).getCell(3).getStringCellValue())
          .isEqualTo("EXPORT_PARENT");
      assertThat(wb.getSheet("部门").getLastRowNum()).isZero();
    }
    var dp = departments.create(parent.id(), null, dept("DEPT_PARENT", "导出父部门"));
    departments.create(parent.id(), dp.id(), dept("DEPT_CHILD", "导出子部门"));
    byte[] department =
        exports.export(
            OrganizationKind.DEPARTMENT,
            new OrganizationFilter(parent.id(), null, "DEPT_CHILD", null, null, 1, 20));
    try (var wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(department))) {
      assertThat(wb.getSheet("机构").getLastRowNum()).isZero();
      assertThat(wb.getSheet("部门").getLastRowNum()).isEqualTo(1);
      assertThat(wb.getSheet("部门").getRow(1).getCell(2).getStringCellValue())
          .isEqualTo("EXPORT_PARENT");
      assertThat(wb.getSheet("部门").getRow(1).getCell(3).getStringCellValue())
          .isEqualTo("DEPT_PARENT");
    }
    mvc.perform(get("/api/v1/organization-options").param("kind", "UNKNOWN"))
        .andExpect(status().isBadRequest());
    mvc.perform(get("/api/v1/organization-options").param("institutionId", parent.id()))
        .andExpect(status().isBadRequest());
  }

  private byte[] sampleWorkbook(boolean cycle) throws Exception {
    try (var wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(exports.template()));
        var out = new java.io.ByteArrayOutputStream()) {
      var row = wb.getSheet("机构").createRow(1);
      String[] values = {"CHILD", "子机构", "", "PARENT", "BRANCH", "0", ""};
      for (int c = 0; c < values.length; c++) row.createCell(c).setCellValue(values[c]);
      row = wb.getSheet("机构").createRow(2);
      values = new String[] {"PARENT", "总机构", "", cycle ? "CHILD" : "", "HEADQUARTERS", "0", ""};
      for (int c = 0; c < values.length; c++) row.createCell(c).setCellValue(values[c]);
      row = wb.getSheet("部门").createRow(1);
      values = new String[] {"DEV", "研发部", "CHILD", "", "TECHNOLOGY", "0", ""};
      for (int c = 0; c < values.length; c++) row.createCell(c).setCellValue(values[c]);
      wb.write(out);
      return out.toByteArray();
    }
  }
}
