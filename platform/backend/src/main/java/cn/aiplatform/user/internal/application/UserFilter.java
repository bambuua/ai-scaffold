package cn.aiplatform.user.internal.application;

/** 用户列表筛选；数据库完成COUNT和LIMIT。 */
public record UserFilter(
    /** 查询机构，可空。 */
    String institutionId,
    /** 是否覆盖下级机构。 */
    boolean includeSubInstitutions,
    /** 精确部门，可空。 */
    String departmentId,
    /** 仅机构直属。 */
    boolean directOnly,
    /** 姓名或ASCII账号搜索。 */
    String keyword,
    /** 可空状态。 */
    String status,
    /** 页码。 */
    int pageNum,
    /** 每页数量。 */
    int pageSize) {}
