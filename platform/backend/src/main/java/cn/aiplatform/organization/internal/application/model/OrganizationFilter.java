package cn.aiplatform.organization.internal.application.model;

/** 组织查询条件；parentId 为空表示不限父级，ROOT 表示顶级。 */
public record OrganizationFilter(
    /** 部门所属机构ID；机构列表不使用此条件。 */
    String institutionId,
    /** 机构范围节点或部门直接上级ID；null不限，ROOT仅顶级；机构是否含子树由下方标志控制。 */
    String parentId,
    /** 可空名称或编码搜索词。 */
    String keyword,
    /** 可空状态筛选，使用稳定状态标识。 */
    String status,
    /** 可空组织类型字典编码。 */
    String type,
    /** 页码，从1开始。 */
    int pageNum,
    /** 每页条数，允许1至100。 */
    int pageSize,
    /** 是否扩展所选机构的子树；机构列表含所选节点，部门列表含子树内部门，不改变归属。 */
    boolean includeSubInstitutions) {
  /** 内部精确查询默认只使用指定机构，避免部门上级选择跨机构。 */
  public OrganizationFilter(
      String institutionId,
      String parentId,
      String keyword,
      String status,
      String type,
      int pageNum,
      int pageSize) {
    this(institutionId, parentId, keyword, status, type, pageNum, pageSize, false);
  }
}
