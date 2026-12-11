package cn.aiplatform.organization.internal.domain.model;

/** 部门业务字段，部门不承担机构联系方式和简称等专属语义。 */
public record DepartmentFields(
    /** 全平台唯一部门编码，规范化为大写，创建后不可改。 */
    String code,
    /** 部门名称，同机构同父部门下唯一。 */
    String name,
    /** 部门类型字典编码，可空。 */
    String typeCode,
    /** 部门负责人用户标识，用户能力未接入时不可设置。 */
    String managerUserId,
    /** 部门描述，可空，最多500字符。 */
    String description,
    /** 同级排序，0–999999，默认0。 */
    int sortOrder) {
  /** 校验部门自身字段，机构归属和父子关系交由用例与领域层级规则验证。 */
  public DepartmentFields {
    code = OrganizationFieldRules.code(code);
    name = OrganizationFieldRules.name(name);
    typeCode = OrganizationFieldRules.optional(typeCode, 64, "typeCode");
    managerUserId = OrganizationFieldRules.optional(managerUserId, 36, "managerUserId");
    description = OrganizationFieldRules.optional(description, 500, "description");
    OrganizationFieldRules.sort(sortOrder);
  }
}
