package cn.aiplatform.organization.internal.domain.repository;

import cn.aiplatform.organization.internal.domain.model.Institution;
import java.util.List;

/** 机构存取端口；实现必须在事务内维护数据库约束。 */
public interface InstitutionRepository {
  /**
   * 按标识读取权威记录，不存在返回空，由调用用例决定业务错误。
   *
   * @return 权威持久化快照，不存在返回空。
   * @param id 稳定对象或任务标识，不存在或不可见应拒绝。
   */
  Institution find(String id);

  /**
   * 有界读取结构校验所需集合，超过容量明确拒绝，不能静默截断。
   *
   * @return 受最大容量约束的当前记录集合。
   */
  List<Institution> all();

  /**
   * 新增数据库记录，唯一和外键约束失败参与调用方事务回滚。
   *
   * @param value 本仓储对应的独立业务对象，含当前字段和版本。
   */
  void insert(Institution value);

  /**
   * 根据对象标识及预期版本更新；影响行数不为1时抛出版本冲突。
   *
   * @param value 本仓储对应的独立业务对象，含当前字段和版本。
   * @param expectedVersion 数据库条件更新使用的原版本。
   */
  void update(Institution value, long expectedVersion);

  /**
   * 根据标识及版本删除已校验对象，引用检查必须在同一结构锁内完成。
   *
   * @param id 稳定对象或任务标识，不存在或不可见应拒绝。
   * @param expectedVersion 数据库条件更新使用的原版本。
   */
  void delete(String id, long expectedVersion);
}
