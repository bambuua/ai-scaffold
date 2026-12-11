package cn.aiplatform.user.internal.interfaces.http;

import cn.aiplatform.organization.api.OrganizationDirectory;
import cn.aiplatform.user.internal.domain.UserAccount;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** HTTP投影与联系方式展示策略，组织名称按当前页批量读取。 */
@Component
public class UserPresenter {
  /** 组织名称公开查询能力。 */
  private final OrganizationDirectory organizations;

  public UserPresenter(OrganizationDirectory organizations) {
    this.organizations = organizations;
  }

  /**
   * 转换有界结果；列表不返回明文联系方式。
   *
   * @param users 当前页或单条详情
   * @param detail 是否管理详情
   * @return HTTP展示投影
   */
  public List<Map<String, Object>> views(List<UserAccount> users, boolean detail) {
    var institutions =
        organizations.names(
            false, users.stream().map(UserAccount::institutionId).collect(Collectors.toSet()));
    var departments =
        organizations.names(
            true,
            users.stream()
                .map(UserAccount::departmentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
    return users.stream()
        .map(
            a -> {
              Map<String, Object> result = new LinkedHashMap<>();
              result.put("id", a.id());
              result.put("username", a.username());
              result.put("displayName", a.displayName());
              result.put("institutionId", a.institutionId());
              result.put("institutionName", institutions.get(a.institutionId()));
              result.put("departmentId", a.departmentId());
              result.put(
                  "departmentName",
                  a.departmentId() == null ? null : departments.get(a.departmentId()));
              result.put("employeeNo", a.employeeNo());
              result.put("email", detail ? a.email() : mask(a.email()));
              result.put("phone", detail ? a.phone() : mask(a.phone()));
              result.put("description", a.description());
              result.put("status", a.status());
              result.put("statusReason", a.statusReason());
              result.put("version", a.version());
              result.put("createdAt", utc(a.createdAt()));
              result.put("updatedAt", utc(a.updatedAt()));
              result.put("closedAt", utc(a.closedAt()));
              result.put("authenticationAvailable", true);
              return result;
            })
        .toList();
  }

  /**
   * 为归属历史批量补充当前组织名称，保留稳定ID供追溯。
   *
   * @param rows 当前页历史
   * @return 含展示名称的当前页
   */
  public List<Map<String, Object>> histories(List<Map<String, Object>> rows) {
    var institutionIds = new HashSet<String>();
    var departmentIds = new HashSet<String>();
    for (var row : rows) {
      for (String key : List.of("from_institution_id", "to_institution_id"))
        if (row.get(key) != null) institutionIds.add(row.get(key).toString());
      for (String key : List.of("from_department_id", "to_department_id"))
        if (row.get(key) != null) departmentIds.add(row.get(key).toString());
    }
    var institutions = organizations.names(false, institutionIds);
    var departments = organizations.names(true, departmentIds);
    return rows.stream()
        .map(
            row -> {
              Map<String, Object> result = new LinkedHashMap<>(row);
              for (String key : List.of("from_institution", "to_institution")) {
                Object id = row.get(key + "_id");
                result.put(
                    key + "_name",
                    id == null
                        ? null
                        : institutions.getOrDefault(id.toString(), "历史机构（" + id + "）"));
              }
              for (String key : List.of("from_department", "to_department")) {
                Object id = row.get(key + "_id");
                result.put(
                    key + "_name",
                    id == null
                        ? null
                        : departments.getOrDefault(id.toString(), "历史部门（" + id + "）"));
              }
              return result;
            })
        .toList();
  }

  private String utc(LocalDateTime time) {
    return time == null ? null : time.toInstant(ZoneOffset.UTC).toString();
  }

  private String mask(String value) {
    return value == null ? null : "***";
  }
}
