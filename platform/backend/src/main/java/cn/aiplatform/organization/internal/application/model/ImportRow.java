package cn.aiplatform.organization.internal.application.model;

/** 工作簿中的组织行；行号用于返回准确错误位置。 */
public record ImportRow(
    /** 工作表对应组织类型。 */
    String kind,
    /** Excel显示行号，从1开始。 */
    int row,
    /** 该类型全平台唯一编码，校验后规范化为大写。 */
    String code,
    /** 组织显示名称，受同级唯一约束。 */
    String name,
    /** 部门所属机构编码；机构行不使用。 */
    String institutionCode,
    /** 同类型上级编码，空表示顶级。 */
    String parentCode,
    /** 组织类型字典编码；部门可空。 */
    String typeCode,
    /** 同级排序，0至999999。 */
    int sortOrder,
    /** 可空业务说明，最多500字。 */
    String description) {}
