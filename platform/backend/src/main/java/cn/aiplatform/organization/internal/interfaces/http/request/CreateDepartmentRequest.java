package cn.aiplatform.organization.internal.interfaces.http.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 部门新增输入，机构归属必须提供且创建后不可直接编辑。 */
public record CreateDepartmentRequest(
    /** 全平台唯一部门编码，1至64位，创建后不可修改。 */
    @NotBlank @Size(max = 64) String code,
    /** 部门名称，规范化去除首尾空白后不超过100字。 */
    @NotBlank @Size(max = 100) String name,
    /** 唯一所属机构ID，必须存在且完整祖先链启用。 */
    @NotBlank String institutionId,
    /** 同一机构内的直接上级部门ID；null表示该机构内顶级部门。 */
    String parentId,
    /** 可空部门类型字典编码；提供时必须启用。 */
    String typeCode,
    /** 可空负责人用户ID；用户模块未接入时禁止设置。 */
    String managerUserId,
    /** 可空部门说明，最多500字。 */
    @Size(max = 500) String description,
    /** 同级显示排序，0至999999；省略时使用0。 */
    @Min(0) @Max(999999) Integer sortOrder) {}
