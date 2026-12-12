package cn.aiplatform.systemmanagement.internal.dictionary.infrastructure;

import cn.aiplatform.systemmanagement.internal.dictionary.application.DictionaryStore.Item;
import cn.aiplatform.systemmanagement.internal.dictionary.application.DictionaryStore.ListedItem;
import cn.aiplatform.systemmanagement.internal.dictionary.application.DictionaryStore.Type;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 读写 F01 既有字典表，保持同一数据来源。 */
@Mapper
public interface DictionaryMapper {
  /**
   * @return 已登记类型目录
   */
  @Select(
      "SELECT code,name,description,sort_order,version FROM sys_dictionary_type WHERE deleted_at IS NULL ORDER BY sort_order,code")
  List<Type> types();

  /**
   * @param code 类型编码
   * @return 类型资料或空
   */
  @Select(
      "SELECT code,name,description,sort_order,version FROM sys_dictionary_type WHERE deleted_at IS NULL AND code=#{code}")
  Type type(String code);

  /**
   * @param type 新类型
   * @return 写入行数
   */
  @Insert(
      "INSERT INTO sys_dictionary_type(code,name,description,sort_order) VALUES(#{code},#{name},#{description},#{sortOrder})")
  int insertType(Type type);

  /**
   * @param type 含原版本的变更内容
   * @return 命中行数
   */
  @Update(
      """
      UPDATE sys_dictionary_type SET name=#{name},description=#{description},
        sort_order=#{sortOrder},version=version+1 WHERE code=#{code} AND version=#{version} AND deleted_at IS NULL
      """)
  int updateType(Type type);

  /**
   * 按稳定顺序分页，保留停用条目。
   *
   * @param page 数据库分页请求
   * @param kind 字典分类
   * @return 数据库分页
   */
  @Select(
      """
      SELECT d.kind,d.code,d.label,d.enabled,d.sort_order,d.version,
        CASE WHEN d.kind='INSTITUTION'
          THEN (SELECT COUNT(*) FROM sys_institution i WHERE i.type_code=d.code)
          WHEN d.kind='DEPARTMENT' THEN (SELECT COUNT(*) FROM sys_department p WHERE p.type_code=d.code)
          ELSE NULL
        END AS reference_count
      FROM sys_org_dictionary d WHERE d.kind=#{kind} AND d.deleted_at IS NULL ORDER BY d.sort_order,d.code
      """)
  IPage<ListedItem> page(Page<ListedItem> page, String kind);

  /**
   * 插入新编码。
   *
   * @param item 新条目
   * @return 影响行数
   */
  @Insert(
      """
      INSERT INTO sys_org_dictionary(kind,code,label,enabled,sort_order,version)
      VALUES(#{kind},#{code},#{label},#{enabled},#{sortOrder},#{version})
      """)
  int insert(Item item);

  /**
   * 仅更新客户端所见版本，禁止更改编码。
   *
   * @param item 条目和原版本
   * @return 影响行数
   */
  @Update(
      """
      UPDATE sys_org_dictionary SET label=#{label},enabled=#{enabled},sort_order=#{sortOrder},version=version+1
      WHERE kind=#{kind} AND code=#{code} AND version=#{version} AND deleted_at IS NULL
      """)
  int update(Item item);

  /**
   * @param kind 字典类型编码
   * @return 锁定后仍可维护的类型
   */
  @Select(
      "SELECT code,name,description,sort_order,version FROM sys_dictionary_type WHERE code=#{kind} AND deleted_at IS NULL FOR UPDATE")
  Type lockType(String kind);

  /**
   * @param kind 类型编码
   * @param version 原版本
   * @return 是否成功删除空类型
   */
  @Update(
      """
    UPDATE sys_dictionary_type SET deleted_at=UTC_TIMESTAMP(6),version=version+1
    WHERE code=#{kind} AND version=#{version} AND deleted_at IS NULL
      AND NOT EXISTS(SELECT 1 FROM sys_org_dictionary WHERE kind=#{kind} AND deleted_at IS NULL)
    """)
  boolean deleteEmptyType(String kind, long version);

  /**
   * @param kind 类型编码
   * @param code 条目编码
   * @param version 原版本
   * @return 是否成功删除未引用的条目
   */
  @Update(
      """
    UPDATE sys_org_dictionary SET enabled=FALSE,deleted_at=UTC_TIMESTAMP(6),version=version+1
    WHERE kind=#{kind} AND code=#{code} AND version=#{version} AND deleted_at IS NULL
      AND (#{kind}!='INSTITUTION' OR NOT EXISTS(SELECT 1 FROM sys_institution WHERE type_code=#{code}))
      AND (#{kind}!='DEPARTMENT' OR NOT EXISTS(SELECT 1 FROM sys_department WHERE type_code=#{code}))
    """)
  boolean deleteUnusedItem(String kind, String code, long version);

  /**
   * @return 与机构、部门写入共用的结构锁版本，避免引用检查和新增组织交错
   */
  @Select("SELECT revision FROM org_tree_lock WHERE id=1 FOR UPDATE")
  long lockStructure();
}
