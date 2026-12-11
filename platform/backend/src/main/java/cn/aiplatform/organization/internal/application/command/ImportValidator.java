package cn.aiplatform.organization.internal.application.command;

import cn.aiplatform.organization.internal.application.model.ImportError;
import cn.aiplatform.organization.internal.application.model.ImportRow;
import cn.aiplatform.organization.internal.application.port.ImportJobStore;
import cn.aiplatform.organization.internal.application.port.OrganizationMetadata;
import cn.aiplatform.organization.internal.domain.model.Department;
import cn.aiplatform.organization.internal.domain.model.DepartmentFields;
import cn.aiplatform.organization.internal.domain.model.Institution;
import cn.aiplatform.organization.internal.domain.model.InstitutionFields;
import cn.aiplatform.organization.internal.domain.model.OrganizationError;
import cn.aiplatform.organization.internal.domain.model.OrganizationKind;
import cn.aiplatform.organization.internal.domain.model.OrganizationStatus;
import cn.aiplatform.organization.internal.domain.repository.DepartmentRepository;
import cn.aiplatform.organization.internal.domain.repository.InstitutionRepository;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** 导入预检只建立候选图，不调用写仓储；父级按拓扑排序，无递归栈溢出。 */
@Component
public class ImportValidator {
  /** 机构权威存取端口；不暴露HTTP或数据库映射。 */
  private final InstitutionRepository institutions;

  /** 部门权威存取端口；负责独立部门表与版本更新。 */
  private final DepartmentRepository departments;

  /** 预检任务快照存储，保留归属、修订和有效期。 */
  private final ImportJobStore jobs;

  /** 组织字典与只读操作记录端口。 */
  private final OrganizationMetadata metadata;

  public ImportValidator(
      InstitutionRepository institutions,
      DepartmentRepository departments,
      ImportJobStore jobs,
      OrganizationMetadata metadata) {
    this.institutions = institutions;
    this.departments = departments;
    this.jobs = jobs;
    this.metadata = metadata;
  }

  public record Validation(List<ImportRow> ordered, List<ImportError> errors) {}

  /**
   * 一次加载权威数据和编码墓碑，避免逐行发起数据库查询。
   *
   * @return 排序后的有效候选与结构化错误列表，不产生业务写入。
   * @param rows 受容量限制的候选导入行，尚未写入业务数据库。
   */
  public Validation validate(List<ImportRow> rows) {
    var errors = new ArrayList<ImportError>();
    var valid = new ArrayList<ImportRow>();
    var seen = new HashSet<String>();
    var used = jobs.usedCodes();
    var types =
        metadata.dictionaries().stream()
            .filter(option -> option.enabled())
            .map(t -> t.kind() + ":" + t.code())
            .collect(Collectors.toSet());
    var existingOrg =
        institutions.all().stream().collect(Collectors.toMap(n -> n.fields().code(), n -> n));
    var existingDept =
        departments.all().stream().collect(Collectors.toMap(n -> n.fields().code(), n -> n));
    var idToCode =
        existingOrg.values().stream()
            .collect(Collectors.toMap(Institution::id, n -> n.fields().code()));
    var deptIdToCode =
        existingDept.values().stream()
            .collect(Collectors.toMap(Department::id, n -> n.fields().code()));
    for (var raw : rows) {
      try {
        var f = normalize(raw);
        String key = raw.kind() + ":" + f.code();
        if (!seen.add(key) || used.contains(key))
          throw new BusinessException(OrganizationError.ORG_DUPLICATE_CODE, "编码重复或曾经使用过");
        if ((f.typeCode() != null || OrganizationKind.INSTITUTION.name().equals(raw.kind()))
            && !types.contains(raw.kind() + ":" + f.typeCode()))
          throw new BusinessException(CommonCode.VALIDATION_ERROR, "组织类型不在启用字典内");
        valid.add(
            new ImportRow(
                raw.kind(),
                raw.row(),
                f.code(),
                f.name(),
                upper(raw.institutionCode()),
                upper(raw.parentCode()),
                f.typeCode(),
                f.sortOrder(),
                f.description()));
      } catch (BusinessException e) {
        errors.add(new ImportError(raw.kind(), raw.row(), e.code(), e.getMessage()));
      }
    }
    var newOrgs =
        valid.stream()
            .filter(r -> OrganizationKind.INSTITUTION.name().equals(r.kind()))
            .collect(Collectors.toMap(ImportRow::code, r -> r));
    var newDepts =
        valid.stream()
            .filter(r -> OrganizationKind.DEPARTMENT.name().equals(r.kind()))
            .collect(Collectors.toMap(ImportRow::code, r -> r));
    var names = new HashSet<String>();
    existingOrg
        .values()
        .forEach(
            n ->
                names.add(
                    "I|"
                        + idToCode.getOrDefault(n.parentId(), "")
                        + "|"
                        + n.fields().name().toLowerCase(Locale.ROOT)));
    existingDept
        .values()
        .forEach(
            n ->
                names.add(
                    "D|"
                        + idToCode.get(n.institutionId())
                        + "|"
                        + deptIdToCode.getOrDefault(n.parentId(), "")
                        + "|"
                        + n.fields().name().toLowerCase(Locale.ROOT)));
    for (var r : valid) {
      String nameKey;
      if (OrganizationKind.INSTITUTION.name().equals(r.kind())) {
        if (!r.parentCode().isEmpty()
            && !existingOrg.containsKey(r.parentCode())
            && !newOrgs.containsKey(r.parentCode())) errors.add(error(r, "上级机构不存在"));
        if (existingOrg.containsKey(r.parentCode())
            && !OrganizationStatus.ACTIVE.equals(existingOrg.get(r.parentCode()).status()))
          errors.add(error(r, "上级机构已停用"));
        nameKey = "I|" + r.parentCode() + "|" + r.name().toLowerCase(Locale.ROOT);
      } else {
        if (!existingOrg.containsKey(r.institutionCode())
            && !newOrgs.containsKey(r.institutionCode())) errors.add(error(r, "所属机构不存在"));
        if (existingOrg.containsKey(r.institutionCode())
            && !OrganizationStatus.ACTIVE.equals(existingOrg.get(r.institutionCode()).status()))
          errors.add(error(r, "所属机构已停用"));
        if (!r.parentCode().isEmpty()) {
          if (!existingDept.containsKey(r.parentCode()) && !newDepts.containsKey(r.parentCode()))
            errors.add(error(r, "上级部门不存在"));
          var oldParent = existingDept.get(r.parentCode());
          var newParent = newDepts.get(r.parentCode());
          if (oldParent != null
              && (!Objects.equals(idToCode.get(oldParent.institutionId()), r.institutionCode())
                  || !OrganizationStatus.ACTIVE.equals(oldParent.status())))
            errors.add(error(r, "上级部门不属于当前启用机构"));
          if (newParent != null && !newParent.institutionCode().equals(r.institutionCode()))
            errors.add(error(r, "上级部门跨机构"));
        }
        nameKey =
            "D|"
                + r.institutionCode()
                + "|"
                + r.parentCode()
                + "|"
                + r.name().toLowerCase(Locale.ROOT);
      }
      if (!names.add(nameKey)) errors.add(error(r, "同级名称重复"));
    }
    var ordered = new ArrayList<ImportRow>();
    ordered.addAll(sort(newOrgs, errors));
    ordered.addAll(sort(newDepts, errors));
    return new Validation(List.copyOf(ordered), List.copyOf(errors));
  }

  /** Kahn排序保持父节点先于子节点，无法出队的节点存在循环。 */
  /** 按实际业务类型规范化导入字段，部门规则不经过机构模型。 */
  private ImportRow normalize(ImportRow raw) {
    if (OrganizationKind.INSTITUTION.name().equals(raw.kind())) {
      var f =
          new InstitutionFields(
              raw.code(),
              raw.name(),
              blank(raw.typeCode()),
              null,
              null,
              null,
              null,
              raw.description(),
              raw.sortOrder());
      return new ImportRow(
          raw.kind(),
          raw.row(),
          f.code(),
          f.name(),
          upper(raw.institutionCode()),
          upper(raw.parentCode()),
          f.typeCode(),
          f.sortOrder(),
          f.description());
    }
    if (OrganizationKind.DEPARTMENT.name().equals(raw.kind())) {
      var f =
          new DepartmentFields(
              raw.code(),
              raw.name(),
              blank(raw.typeCode()),
              null,
              raw.description(),
              raw.sortOrder());
      return new ImportRow(
          raw.kind(),
          raw.row(),
          f.code(),
          f.name(),
          upper(raw.institutionCode()),
          upper(raw.parentCode()),
          f.typeCode(),
          f.sortOrder(),
          f.description());
    }
    throw new BusinessException(CommonCode.VALIDATION_ERROR, "导入组织类型无效");
  }

  private List<ImportRow> sort(Map<String, ImportRow> rows, List<ImportError> errors) {
    var children = new HashMap<String, List<ImportRow>>();
    var pending = new ArrayDeque<ImportRow>();
    rows.values().stream()
        .sorted(Comparator.comparingInt(ImportRow::row))
        .forEach(
            r -> {
              if (rows.containsKey(r.parentCode()))
                children.computeIfAbsent(r.parentCode(), k -> new ArrayList<>()).add(r);
              else pending.add(r);
            });
    var ordered = new ArrayList<ImportRow>();
    while (!pending.isEmpty()) {
      var r = pending.remove();
      ordered.add(r);
      pending.addAll(children.getOrDefault(r.code(), List.of()));
    }
    var done = ordered.stream().map(ImportRow::code).collect(Collectors.toSet());
    rows.values().stream()
        .filter(r -> !done.contains(r.code()))
        .forEach(r -> errors.add(error(r, "父级关系形成循环")));
    return ordered;
  }

  private ImportError error(ImportRow r, String message) {
    return new ImportError(r.kind(), r.row(), "IMPORT_INVALID", message);
  }

  private String upper(String s) {
    return s == null ? "" : s.strip().toUpperCase(Locale.ROOT);
  }

  private String blank(String s) {
    return s == null || s.isBlank() ? null : s.strip();
  }
}
