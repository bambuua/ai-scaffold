package cn.aiplatform.organization.internal.domain.model;

/** 机构业务字段；独立于部门，后续机构字段变更不会污染部门模型。 */
public record InstitutionFields(
    /** 大写唯一编码，创建后不变且历史使用后不可复用。 */
    String code,
    /** 机构名称，同父机构下规范化后唯一。 */
    String name,
    /** 机构类型字典编码，必填并由应用检查启用状态。 */
    String typeCode,
    /** 机构简称，可空，最多100字符。 */
    String shortName,
    /** 负责人用户标识，可空，用户能力接入后才能验证和设置。 */
    String managerUserId,
    /** 联系人，可空，审计时按敏感字段脱敏。 */
    String contactName,
    /** 联系电话，可空，最多32字符，不代表已验证真实性。 */
    String contactPhone,
    /** 机构说明，可空，最多500字符。 */
    String description,
    /** 同级排序值，0–999999，值相同以名称和标识稳定排序。 */
    int sortOrder) {
  /** 规范化机构输入并检查自身字段约束；字典、权限及层级由应用用例负责。 */
  public InstitutionFields {
    code = OrganizationFieldRules.code(code);
    name = OrganizationFieldRules.name(name);
    typeCode = OrganizationFieldRules.optional(typeCode, 64, "typeCode");
    shortName = OrganizationFieldRules.optional(shortName, 100, "shortName");
    managerUserId = OrganizationFieldRules.optional(managerUserId, 36, "managerUserId");
    contactName = OrganizationFieldRules.optional(contactName, 100, "contactName");
    contactPhone = OrganizationFieldRules.optional(contactPhone, 32, "contactPhone");
    description = OrganizationFieldRules.optional(description, 500, "description");
    OrganizationFieldRules.sort(sortOrder);
    if (contactPhone != null && !contactPhone.matches("[0-9+() -]+"))
      OrganizationFieldRules.fail("contactPhone", "联系电话格式无效");
  }
}
