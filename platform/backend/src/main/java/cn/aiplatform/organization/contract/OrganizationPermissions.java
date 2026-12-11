package cn.aiplatform.organization.contract;

import cn.aiplatform.authorization.contract.PermissionContributor;
import cn.aiplatform.authorization.contract.PermissionDefinition;
import java.util.List;
import org.springframework.stereotype.Component;

/** 本模块业务权限权威定义；接口声明与用例复用稳定常量，不维护HTTP路径副本。 */
@Component
public final class OrganizationPermissions implements PermissionContributor {
  /** 部门：新增。 */
  public static final String DEPARTMENT_CREATE = "department.create";

  /** 部门：删除。 */
  public static final String DEPARTMENT_DELETE = "department.delete";

  /** 部门：导出。 */
  public static final String DEPARTMENT_EXPORT = "department.export";

  /** 部门：导入。 */
  public static final String DEPARTMENT_IMPORT = "department.import";

  /** 部门：调整层级。 */
  public static final String DEPARTMENT_MOVE = "department.move";

  /** 部门：查看。 */
  public static final String DEPARTMENT_READ = "department.read";

  /** 部门：启停/生命周期。 */
  public static final String DEPARTMENT_STATUS = "department.status";

  /** 部门：修改。 */
  public static final String DEPARTMENT_UPDATE = "department.update";

  /** 机构：新增。 */
  public static final String INSTITUTION_CREATE = "institution.create";

  /** 机构：删除。 */
  public static final String INSTITUTION_DELETE = "institution.delete";

  /** 机构：导出。 */
  public static final String INSTITUTION_EXPORT = "institution.export";

  /** 机构：导入。 */
  public static final String INSTITUTION_IMPORT = "institution.import";

  /** 机构：调整层级。 */
  public static final String INSTITUTION_MOVE = "institution.move";

  /** 机构：查看。 */
  public static final String INSTITUTION_READ = "institution.read";

  /** 机构：启停/生命周期。 */
  public static final String INSTITUTION_STATUS = "institution.status";

  /** 机构：修改。 */
  public static final String INSTITUTION_UPDATE = "institution.update";

  /** 组织数据：导出。 */
  public static final String ORGANIZATION_EXPORT = "organization.export";

  /** 组织数据：导入。 */
  public static final String ORGANIZATION_IMPORT = "organization.import";

  @Override
  public List<PermissionDefinition> definitions() {
    return List.of(
        new PermissionDefinition(
            DEPARTMENT_CREATE,
            "部门：新增",
            "department",
            "DEPARTMENT",
            "create",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("department.read")),
        new PermissionDefinition(
            DEPARTMENT_DELETE,
            "部门：删除",
            "department",
            "DEPARTMENT",
            "delete",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("department.read")),
        new PermissionDefinition(
            DEPARTMENT_EXPORT,
            "部门：导出",
            "department",
            "DEPARTMENT",
            "export",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("department.read")),
        new PermissionDefinition(
            DEPARTMENT_IMPORT,
            "部门：导入",
            "department",
            "DEPARTMENT",
            "import",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("department.read")),
        new PermissionDefinition(
            DEPARTMENT_MOVE,
            "部门：调整层级",
            "department",
            "DEPARTMENT",
            "move",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("department.read")),
        new PermissionDefinition(
            DEPARTMENT_READ,
            "部门：查看",
            "department",
            "DEPARTMENT",
            "read",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of()),
        new PermissionDefinition(
            DEPARTMENT_STATUS,
            "部门：启停/生命周期",
            "department",
            "DEPARTMENT",
            "status",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("department.read")),
        new PermissionDefinition(
            DEPARTMENT_UPDATE,
            "部门：修改",
            "department",
            "DEPARTMENT",
            "update",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("department.read")),
        new PermissionDefinition(
            INSTITUTION_CREATE,
            "机构：新增",
            "institution",
            "INSTITUTION",
            "create",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("institution.read")),
        new PermissionDefinition(
            INSTITUTION_DELETE,
            "机构：删除",
            "institution",
            "INSTITUTION",
            "delete",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("institution.read")),
        new PermissionDefinition(
            INSTITUTION_EXPORT,
            "机构：导出",
            "institution",
            "INSTITUTION",
            "export",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("institution.read")),
        new PermissionDefinition(
            INSTITUTION_IMPORT,
            "机构：导入",
            "institution",
            "INSTITUTION",
            "import",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("institution.read")),
        new PermissionDefinition(
            INSTITUTION_MOVE,
            "机构：调整层级",
            "institution",
            "INSTITUTION",
            "move",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("institution.read")),
        new PermissionDefinition(
            INSTITUTION_READ,
            "机构：查看",
            "institution",
            "INSTITUTION",
            "read",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of()),
        new PermissionDefinition(
            INSTITUTION_STATUS,
            "机构：启停/生命周期",
            "institution",
            "INSTITUTION",
            "status",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("institution.read")),
        new PermissionDefinition(
            INSTITUTION_UPDATE,
            "机构：修改",
            "institution",
            "INSTITUTION",
            "update",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of("institution.read")),
        new PermissionDefinition(
            ORGANIZATION_EXPORT,
            "组织数据：导出",
            "organization",
            "ORGANIZATION",
            "export",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of()),
        new PermissionDefinition(
            ORGANIZATION_IMPORT,
            "组织数据：导入",
            "organization",
            "ORGANIZATION",
            "import",
            PermissionDefinition.DataMode.SCOPED,
            PermissionDefinition.Risk.NORMAL,
            List.of()));
  }
}
