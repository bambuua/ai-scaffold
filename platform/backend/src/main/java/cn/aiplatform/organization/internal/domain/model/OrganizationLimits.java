package cn.aiplatform.organization.internal.domain.model;

/** 组织领域稳定边界集中命名；与部署有关的资源阈值通过配置管理。 */
public final class OrganizationLimits {
  /** 新建记录的初始乐观锁版本。 */
  public static final long INITIAL_VERSION = 1L;

  /** 列表未显式传页大小时的默认值。 */
  public static final int DEFAULT_PAGE_SIZE = 20;

  /** 单次分页最大条数，限制请求资源消耗。 */
  public static final int MAX_PAGE_SIZE = 100;

  /** 当前明确支持的结构处理及单次导入最大节点数。 */
  public static final int MAX_BATCH_SIZE = 10000;

  /** 数据库唯一键使用的根作用域值，不是用户可选组织ID。 */
  public static final String ROOT_KEY = "ROOT";

  /** API按层加载时表示只查询根节点的筛选值。 */
  public static final String ROOT_FILTER = "ROOT";

  private OrganizationLimits() {}
}
