package cn.aiplatform.organization.internal.application.model;

import cn.aiplatform.organization.internal.domain.model.Department;
import cn.aiplatform.organization.internal.domain.model.Institution;
import cn.aiplatform.organization.internal.domain.model.OrganizationKind;
import cn.aiplatform.organization.internal.domain.model.OrganizationStatus;
import java.util.List;

/** 统一目录只读投影，不是机构/部门共用的业务实体，也不用于写回数据库。 */
public record OrganizationView(
    /** 稳定对象标识。 */
    String id,
    /** 投影对象类型INSTITUTION或DEPARTMENT。 */
    String kind,
    /** 部门所属机构；机构投影取自身ID，便于选择器关联。 */
    String institutionId,
    /** 同类型直接上级，可空表示根。 */
    String parentId,
    /** 创建后不变的唯一编码。 */
    String code,
    /** 当前显示名称。 */
    String name,
    /** 所属字典类型编码，可空。 */
    String typeCode,
    /** 机构简称，部门为空。 */
    String shortName,
    /** 经用户能力验证的负责人标识，未接入为空。 */
    String managerUserId,
    /** 机构联系人，部门为空。 */
    String contactName,
    /** 机构联系电话，部门为空。 */
    String contactPhone,
    /** 当前业务描述，可空。 */
    String description,
    /** 同级排序值。 */
    int sortOrder,
    /** 组织启用状态。 */
    OrganizationStatus status,
    /** 本次读取的乐观锁版本。 */
    long version,
    /** UTC创建时间。 */
    String createdAt,
    /** UTC最后修改时间。 */
    String updatedAt,
    /** 从根到当前节点的稳定标识路径，不是名称路径。 */
    List<String> path,
    /** 直属同类型下级数量，不含更深后代。 */
    long childCount,
    /** 机构直属部门数；部门投影为0。 */
    long departmentCount,
    /** 成员能力未接入时为空，不能解释成0。 */
    Long memberCount,
    /** 是否可以提供真实成员查询。 */
    boolean membersAvailable,
    /** 当前节点实际所属机构名称；机构投影为自身名称。 */
    String institutionName) {
  /** 将独立机构模型转换为目录投影，不把投影作为持久化实体使用。 */
  public static OrganizationView institution(
      Institution n, List<String> path, long children, long departments) {
    var f = n.fields();
    return new OrganizationView(
        n.id(),
        OrganizationKind.INSTITUTION.name(),
        n.id(),
        n.parentId(),
        f.code(),
        f.name(),
        f.typeCode(),
        f.shortName(),
        f.managerUserId(),
        f.contactName(),
        f.contactPhone(),
        f.description(),
        f.sortOrder(),
        n.status(),
        n.version(),
        n.createdAt(),
        n.updatedAt(),
        path,
        children,
        departments,
        null,
        false,
        null);
  }

  /** 将独立部门模型转换为目录投影，不引入机构专属字段。 */
  public static OrganizationView department(Department n, List<String> path, long children) {
    var f = n.fields();
    return new OrganizationView(
        n.id(),
        OrganizationKind.DEPARTMENT.name(),
        n.institutionId(),
        n.parentId(),
        f.code(),
        f.name(),
        f.typeCode(),
        null,
        f.managerUserId(),
        null,
        null,
        f.description(),
        f.sortOrder(),
        n.status(),
        n.version(),
        n.createdAt(),
        n.updatedAt(),
        path,
        children,
        0,
        null,
        false,
        null);
  }

  /** 补充批量聚合结果和当前路径，保留原始业务快照。 */
  public OrganizationView withTree(
      List<String> path, long children, long departments, String institutionName) {
    return new OrganizationView(
        id,
        kind,
        institutionId,
        parentId,
        code,
        name,
        typeCode,
        shortName,
        managerUserId,
        contactName,
        contactPhone,
        description,
        sortOrder,
        status,
        version,
        createdAt,
        updatedAt,
        path,
        children,
        departments,
        memberCount,
        membersAvailable,
        institutionName);
  }

  /**
   * 补充来自用户权威服务的真实直属成员数。
   *
   * @param count 直属成员数
   * @return 已接入成员能力的投影
   */
  public OrganizationView withMembers(long count) {
    return new OrganizationView(
        id,
        kind,
        institutionId,
        parentId,
        code,
        name,
        typeCode,
        shortName,
        managerUserId,
        contactName,
        contactPhone,
        description,
        sortOrder,
        status,
        version,
        createdAt,
        updatedAt,
        path,
        childCount,
        departmentCount,
        count,
        true,
        institutionName);
  }
}
