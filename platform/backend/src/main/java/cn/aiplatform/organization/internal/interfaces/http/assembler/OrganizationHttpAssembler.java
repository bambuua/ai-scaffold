package cn.aiplatform.organization.internal.interfaces.http.assembler;

import cn.aiplatform.organization.internal.application.model.OrganizationView;
import cn.aiplatform.organization.internal.domain.model.DepartmentFields;
import cn.aiplatform.organization.internal.domain.model.InstitutionFields;
import cn.aiplatform.organization.internal.interfaces.http.request.CreateDepartmentRequest;
import cn.aiplatform.organization.internal.interfaces.http.request.CreateInstitutionRequest;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;

/** 只负责 HTTP 输入转换，PATCH 的缺失和显式 null 语义在此统一解释。 */
public final class OrganizationHttpAssembler {
  private OrganizationHttpAssembler() {}

  /**
   * 将HTTP新增请求转换为领域字段，由领域构造器规范化并校验。
   *
   * @return 独立机构字段，不复用部门模型。
   * @param r HTTP新增请求DTO，仅包含允许字段。
   */
  public static InstitutionFields institutionFields(CreateInstitutionRequest r) {
    return new InstitutionFields(
        r.code(),
        r.name(),
        r.typeCode(),
        r.shortName(),
        r.managerUserId(),
        r.contactName(),
        r.contactPhone(),
        r.description(),
        r.sortOrder() == null ? 0 : r.sortOrder());
  }

  /**
   * 部门使用独立输入，不接收机构专属的简称或联系方式。
   *
   * @return 独立部门字段，不接收机构专属字段。
   * @param r HTTP新增请求DTO，仅包含允许字段。
   */
  public static DepartmentFields departmentFields(CreateDepartmentRequest r) {
    return new DepartmentFields(
        r.code(),
        r.name(),
        r.typeCode(),
        r.managerUserId(),
        r.description(),
        r.sortOrder() == null ? 0 : r.sortOrder());
  }

  /**
   * 检查版本及字段白名单，禁止通过 PATCH 修改编码、上级或所属机构。
   *
   * @return 经过格式校验的预期版本。
   * @param patch 通过白名单和版本检查的部分更新输入。
   */
  public static long version(JsonNode patch) {
    if (!patch.isObject()
        || !patch.has("version")
        || !patch.get("version").isIntegralNumber()
        || !patch.get("version").canConvertToLong()
        || patch.get("version").asLong() < 1)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "必须提供有效版本");
    Set<String> allowed =
        Set.of(
            "version",
            "name",
            "typeCode",
            "shortName",
            "managerUserId",
            "contactName",
            "contactPhone",
            "description",
            "sortOrder");
    patch
        .propertyNames()
        .forEach(
            name -> {
              if (!allowed.contains(name))
                throw new BusinessException(
                    CommonCode.VALIDATION_ERROR, "存在不允许修改的字段", Map.of("field", name));
            });
    return patch.get("version").asLong();
  }

  /**
   * 解释PATCH缺失为保持、显式空值为清除，不能改写不可变字段。
   *
   * @return 按PATCH语义合并的机构字段。
   * @param old 编辑前的只读快照，供PATCH语义合并。
   * @param p PATCH字段文档，缺失保持、显式null清除。
   */
  public static InstitutionFields mergeInstitution(OrganizationView old, JsonNode p) {
    int sort = old.sortOrder();
    if (p.has("sortOrder")) {
      if (!p.get("sortOrder").isIntegralNumber() || !p.get("sortOrder").canConvertToInt())
        throw new BusinessException(CommonCode.VALIDATION_ERROR, "排序必须为整数");
      sort = p.get("sortOrder").asInt();
    }
    return new InstitutionFields(
        old.code(),
        text(p, "name", old.name()),
        text(p, "typeCode", old.typeCode()),
        text(p, "shortName", old.shortName()),
        text(p, "managerUserId", old.managerUserId()),
        text(p, "contactName", old.contactName()),
        text(p, "contactPhone", old.contactPhone()),
        text(p, "description", old.description()),
        sort);
  }

  /**
   * 合并部门独立字段；缺失保持，显式空值清除。
   *
   * @return 按PATCH语义合并的部门字段。
   * @param old 编辑前的只读快照，供PATCH语义合并。
   * @param p PATCH字段文档，缺失保持、显式null清除。
   */
  public static DepartmentFields mergeDepartment(OrganizationView old, JsonNode p) {
    if (p.has("shortName") || p.has("contactName") || p.has("contactPhone"))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "部门不接受机构专属字段");
    int sort = old.sortOrder();
    if (p.has("sortOrder")) {
      if (!p.get("sortOrder").isIntegralNumber() || !p.get("sortOrder").canConvertToInt())
        throw new BusinessException(CommonCode.VALIDATION_ERROR, "排序必须为整数");
      sort = p.get("sortOrder").asInt();
    }
    return new DepartmentFields(
        old.code(),
        text(p, "name", old.name()),
        text(p, "typeCode", old.typeCode()),
        text(p, "managerUserId", old.managerUserId()),
        text(p, "description", old.description()),
        sort);
  }

  /**
   * 删除使用标准 ETag 版本，缺失与冲突分别映射为428和412。
   *
   * @return 通过当前版本比对的删除预期版本。
   * @param value If-Match头，必须为双引号包围的整数版本；null表示未提供。
   * @param actual 当前权威版本，用于检查请求是否过期。
   */
  public static long etag(String value, long actual) {
    if (value == null) throw new BusinessException(CommonCode.ETAG_REQUIRED, "删除前必须提供 If-Match 版本");
    if (!value.matches("\"[0-9]+\""))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "If-Match 格式无效");
    long expected;
    try {
      expected = Long.parseLong(value.substring(1, value.length() - 1));
    } catch (NumberFormatException e) {
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "版本无效");
    }
    if (expected != actual) throw new BusinessException(CommonCode.ETAG_MISMATCH, "数据已更新，请重新预览");
    return expected;
  }

  private static String text(JsonNode p, String field, String previous) {
    if (!p.has(field)) return previous;
    if (p.get(field).isNull()) return null;
    if (!p.get(field).isTextual())
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "字段必须为文本", Map.of("field", field));
    return p.get(field).asText();
  }
}
