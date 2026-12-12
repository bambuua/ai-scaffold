package cn.aiplatform.systemmanagement.internal.dictionary.application;

import java.util.List;

/** 组织字典的分页及条件写入契约。 */
public interface DictionaryStore {
  /** 字典类型资料，编码发布后保持稳定。 */
  record Type(String code, String name, String description, int sortOrder, long version) {}

  /**
   * @return 按排序和编码排列的类型
   */
  List<Type> types();

  /**
   * @param code 类型编码
   * @return 类型资料或空
   */
  Type type(String code);

  /**
   * @param type 新类型
   */
  void insertType(Type type);

  /**
   * @param type 更新资料及原版本
   * @return 是否命中原版本
   */
  boolean updateType(Type type);

  /** 字典条目及并发版本。 */
  record Item(
      String kind, String code, String label, boolean enabled, int sortOrder, long version) {}

  /** 数据库分页结果。 */
  record Items(List<ListedItem> records, long total, int pageNum, int pageSize) {}

  /** 分页项附带真实业务记录数，写请求不接受引用数量。 */
  record ListedItem(
      String kind,
      String code,
      String label,
      boolean enabled,
      int sortOrder,
      long version,
      Long referenceCount) {}

  /**
   * 按字典分类分页。
   *
   * @param kind 字典分类
   * @param number 页码
   * @param size 每页行数
   * @return 字典分页
   */
  Items page(String kind, int number, int size);

  /**
   * 新增不可复用的编码。
   *
   * @param item 新条目
   */
  void insert(Item item);

  /**
   * 按复合主键及原版本更新。
   *
   * @param item 条目和原版本
   * @return 是否命中版本
   */
  boolean update(Item item);

  /**
   * @param kind 字典类型编码
   * @return 锁定后仍可维护的类型
   */
  Type lockType(String kind);

  /**
   * @param kind 类型编码
   * @param version 原版本
   * @return 是否成功删除空类型
   */
  boolean deleteEmptyType(String kind, long version);

  /**
   * @param kind 类型编码
   * @param code 条目编码
   * @param version 原版本
   * @return 是否成功删除未引用的条目
   */
  boolean deleteUnusedItem(String kind, String code, long version);
}
