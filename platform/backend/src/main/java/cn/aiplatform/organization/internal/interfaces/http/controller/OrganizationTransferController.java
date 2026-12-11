package cn.aiplatform.organization.internal.interfaces.http.controller;

import cn.aiplatform.organization.contract.OrganizationPermissions;
import cn.aiplatform.organization.internal.application.command.OrganizationImports;
import cn.aiplatform.organization.internal.application.model.ImportPreview;
import cn.aiplatform.organization.internal.application.model.OrganizationFilter;
import cn.aiplatform.organization.internal.application.query.OrganizationExports;
import cn.aiplatform.organization.internal.domain.model.OrganizationError;
import cn.aiplatform.organization.internal.domain.model.OrganizationKind;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ApiAccess;
import java.io.IOException;
import java.security.Principal;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 工作簿传输入口，预检与确认必须分两次请求。 */
@RestController
@RequestMapping("/api/v1")
public class OrganizationTransferController {
  /** 预检和原子提交用例，核对任务归属和有效期。 */
  private final OrganizationImports imports;

  /** 一致读取和有界工作簿导出用例。 */
  private final OrganizationExports exports;

  public OrganizationTransferController(OrganizationImports imports, OrganizationExports exports) {
    this.imports = imports;
    this.exports = exports;
  }

  public record CommitRequest(String previewToken) {}

  /**
   * 上传文件只生成预检结果，确认前不会写入组织业务数据。
   *
   * @return 任务及结构化预检错误，不写组织业务数据。
   * @param file 受10MB边界限制的上传工作簿。
   * @param actor 来自可信认证上下文的操作者标识。
   */
  @PostMapping("/organization-imports")
  @ResponseStatus(HttpStatus.ACCEPTED)
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.ORGANIZATION_IMPORT,
      name = "上传文件只生成预检结果，确认前不会写入组织业务数据。")
  public ImportPreview preview(@RequestParam("file") MultipartFile file, Principal actor)
      throws IOException {
    if (file.isEmpty() || file.getSize() > 10 * 1024 * 1024)
      throw new BusinessException(OrganizationError.IMPORT_INVALID, "文件为空或超过10MB");
    return imports.preview(file.getBytes(), actor.getName());
  }

  /**
   * 查询原创建者的导入任务，禁止通过标识访问他人任务。
   *
   * @return 原创建者可见的任务结果。
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   * @param actor 来自可信认证上下文的操作者标识。
   */
  @GetMapping("/organization-imports/{id}")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.ORGANIZATION_IMPORT,
      name = "查询原创建者的导入任务，禁止通过标识访问他人任务。")
  public ImportPreview get(@PathVariable String id, Principal actor) {
    return imports.get(id, actor.getName());
  }

  /**
   * 核对任务归属、令牌、有效期和修订号后执行幂等导入。
   *
   * @return 首次成功或幂等重复确认的任务结果。
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   * @param request 已经边界校验的指令，授权身份来自服务器。
   * @param actor 来自可信认证上下文的操作者标识。
   */
  @PostMapping("/organization-imports/{id}/commit")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.ORGANIZATION_IMPORT,
      name = "核对任务归属、令牌、有效期和修订号后执行幂等导入。")
  public ImportPreview commit(
      @PathVariable String id, @RequestBody CommitRequest request, Principal actor) {
    return imports.commit(id, request.previewToken(), actor.getName());
  }

  /**
   * 在一致读取事务中输出授权范围内的组织工作簿，文本不作为公式执行。
   *
   * @return 纯文本XLSX工作簿字节。
   * @param kind 可空组织类型，省略表示无筛选的全部可见数据
   * @param institutionId 部门所属机构筛选
   * @param parentId 同类型直接上级筛选
   * @param keyword 名称或编码搜索词
   * @param status 状态筛选
   * @param type 组织类型字典筛选
   * @param includeSubInstitutions 机构/部门筛选是否包含下级机构，与页面列表显式传递的范围一致
   */
  @GetMapping("/organization-exports")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.ORGANIZATION_EXPORT,
      name = "在一致读取事务中输出授权范围内的组织工作簿，文本不作为公式执行。")
  public ResponseEntity<byte[]> export(
      @RequestParam(required = false) String kind,
      @RequestParam(required = false) String institutionId,
      @RequestParam(required = false) String parentId,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String type,
      @RequestParam(defaultValue = "false") boolean includeSubInstitutions) {
    OrganizationKind selected = null;
    if (kind != null) {
      try {
        selected = OrganizationKind.valueOf(kind);
      } catch (IllegalArgumentException failure) {
        throw new BusinessException(CommonCode.VALIDATION_ERROR, "导出组织类型无效");
      }
    }
    if (selected == null
        && (institutionId != null
            || parentId != null
            || keyword != null
            || status != null
            || type != null))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "筛选导出必须指定机构或部门类型");
    var filter =
        new OrganizationFilter(
            institutionId, parentId, keyword, status, type, 1, 100, includeSubInstitutions);
    return download(exports.export(selected, filter), "organizations.xlsx");
  }

  /**
   * 生成空白版本模板，不在模板中泄露现有组织数据。
   *
   * @return 不含真实业务数据的导入模板字节。
   */
  @GetMapping("/organization-imports/template")
  @ApiAccess(
      kind = ApiAccess.Kind.PROTECTED,
      permission = OrganizationPermissions.ORGANIZATION_IMPORT,
      name = "生成空白版本模板，不在模板中泄露现有组织数据。")
  public ResponseEntity<byte[]> template() {
    return download(exports.template(), "organization-template.xlsx");
  }

  private ResponseEntity<byte[]> download(byte[] content, String name) {
    return ResponseEntity.ok()
        .contentType(
            MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment().filename(name).build().toString())
        .body(content);
  }
}
