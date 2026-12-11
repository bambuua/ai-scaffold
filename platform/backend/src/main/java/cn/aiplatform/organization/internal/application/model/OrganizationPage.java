package cn.aiplatform.organization.internal.application.model;

import java.util.List;

/** 应用查询页，不携带 HTTP 或数据库类型。 */
public record OrganizationPage(
    /** 当前页数据。 */
    List<OrganizationView> items,
    /** 符合筛选条件的总记录数。 */
    long total,
    /** 当前页码，从1开始。 */
    int pageNum,
    /** 每页条数。 */
    int pageSize) {}
