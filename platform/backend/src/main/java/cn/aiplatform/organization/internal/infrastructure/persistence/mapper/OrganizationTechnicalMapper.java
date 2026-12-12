package cn.aiplatform.organization.internal.infrastructure.persistence.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 显式锁、审计和注册元数据 SQL，统一留在持久化基础设施。 */
@Mapper
public interface OrganizationTechnicalMapper {
  /**
   * 先锁定共享行，随后才允许读取树并执行结构写入。
   *
   * @return 已锁定共享结构行的当前修订号。
   */
  @Select("SELECT revision FROM org_tree_lock WHERE id=1 FOR UPDATE")
  long lock();

  /**
   * 读取当前组织修订号，用于识别过期的导入预检。
   *
   * @return 当前全局组织修订号。
   */
  @Select("SELECT revision FROM org_tree_lock WHERE id=1")
  long revision();

  /** 增加结构修订号，事务失败不保留此次变化。 */
  @Update("UPDATE org_tree_lock SET revision=revision+1 WHERE id=1")
  void bump();

  /**
   * 以唯一键保留组织编码，重复编码触发数据库冲突。
   *
   * @param kind 机构或部门固定类型标识。
   * @param code 已定义响应码或规范化业务编码，具体由方法契约限定。
   */
  @Insert("INSERT INTO sys_org_code_tombstone(kind,code) VALUES(#{kind},#{code})")
  void reserve(@Param("kind") String kind, @Param("code") String code);

  /**
   * 参数化查询字典中类型是否启用，不接受外部SQL片段。
   *
   * @return 当前启用字典匹配数量。
   * @param kind 机构或部门固定类型标识。
   * @param code 已定义响应码或规范化业务编码，具体由方法契约限定。
   */
  @Select(
      "SELECT COUNT(*) FROM sys_org_dictionary WHERE deleted_at IS NULL AND kind=#{kind} AND code=#{code} AND enabled=TRUE")
  int validType(@Param("kind") String kind, @Param("code") String code);

  /**
   * 追加待投递事件及稳定事件ID，供消费端按ID去重。
   *
   * @param eventId 唯一事件标识，供消费去重使用。
   * @param kind 机构或部门固定类型标识。
   * @param objectId 可空被操作对象标识，为空时查询授权范围内最近记录。
   * @param version 对象版本，写指令为预期值、事件记录为成功后的新值。
   * @param payload 不包含凭据的任务或事件数据JSON。
   */
  @Insert(
      "INSERT INTO sys_outbox(id,aggregate_type,aggregate_id,aggregate_version,payload) VALUES(#{eventId},#{kind},#{objectId},#{version},#{payload})")
  void event(
      @Param("eventId") String eventId,
      @Param("kind") String kind,
      @Param("objectId") String objectId,
      @Param("version") long version,
      @Param("payload") String payload);

  /**
   * 统计全部资源引用，包含历史失效记录。
   *
   * @return 包含失效记录的全部历史引用数。
   * @param kind 机构或部门固定类型标识。
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   */
  @Select("SELECT COUNT(*) FROM sys_org_reference WHERE object_kind=#{kind} AND object_id=#{id}")
  int references(@Param("kind") String kind, @Param("id") String id);

  /**
   * 仅统计有效引用，与历史引用的删除语义区分。
   *
   * @return 当前有效引用数量。
   * @param kind 机构或部门固定类型标识。
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   */
  @Select(
      "SELECT COUNT(*) FROM sys_org_reference WHERE object_kind=#{kind} AND object_id=#{id} AND active=TRUE")
  int activeReferences(@Param("kind") String kind, @Param("id") String id);

  /**
   * 读取来源模块安装声明，结合真实业务表证据判断。
   *
   * @return 来源模块的安装声明，需结合真实表证据判断。
   */
  @Select(
      "SELECT CONCAT(module_name,':',state,':',COALESCE(schema_version,'')) FROM sys_org_module_state")
  List<String> moduleStates();

  /**
   * 读取当前数据库表名，用于核对模块是否确实未安装。
   *
   * @return 当前数据库表名集合，不读取业务行内容。
   */
  @Select("SELECT LOWER(table_name) FROM information_schema.tables WHERE table_schema=DATABASE()")
  List<String> tables();

  /**
   * 查询包含墓碑的编码使用记录，防止重复分配。
   *
   * @return 编码是否已经使用或保留墓碑的判断结果。
   * @param kind 机构或部门固定类型标识。
   * @param code 已定义响应码或规范化业务编码，具体由方法契约限定。
   */
  @Select("SELECT COUNT(*) FROM sys_org_code_tombstone WHERE kind=#{kind} AND code=#{code}")
  int codeUsed(@Param("kind") String kind, @Param("code") String code);
}
