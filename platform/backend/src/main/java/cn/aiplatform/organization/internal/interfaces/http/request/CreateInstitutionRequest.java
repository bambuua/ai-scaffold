package cn.aiplatform.organization.internal.interfaces.http.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 机构新增输入，仅包含机构允许写入的字段；不接收部门所属机构字段。 */
public record CreateInstitutionRequest(
    /** 全平台唯一机构编码，1至64位，创建后不可修改。 */
    @NotBlank @Size(max = 64) String code,
    /** 机构名称，规范化去除首尾空白后不超过100字。 */
    @NotBlank @Size(max = 100) String name,
    /** 直接上级机构ID；null表示顶级机构。 */
    String parentId,
    /** 机构类型字典编码，必须对应启用的机构类型。 */
    String typeCode,
    /** 可空机构简称，最多100字。 */
    @Size(max = 100) String shortName,
    /** 可空负责人用户ID；用户模块未接入时禁止设置。 */
    String managerUserId,
    /** 可空联系人姓名，最多100字。 */
    @Size(max = 100) String contactName,
    /** 可空联系电话文本，最多32字符，不作为数值处理。 */
    @Size(max = 32) String contactPhone,
    /** 可空机构说明，最多500字。 */
    @Size(max = 500) String description,
    /** 同级显示排序，0至999999；省略时使用0。 */
    @Min(0) @Max(999999) Integer sortOrder) {}
