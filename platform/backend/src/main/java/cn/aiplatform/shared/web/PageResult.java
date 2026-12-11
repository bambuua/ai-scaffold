package cn.aiplatform.shared.web;

import java.util.List;

/** 统一页码分页响应，数据在数据库完成分页。 */
public record PageResult<T>(
    /** 当前筛选和权限范围内的数据，不包含其他页记录。 */
    List<T> items,
    /** 当前筛选及权限范围内的总记录数。 */
    long total,
    /** 当前页码，从1开始。 */
    int pageNum,
    /** 每页条数。 */
    int pageSize) {}
