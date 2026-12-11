package cn.aiplatform.organization.internal.infrastructure.persistence.repository;

import cn.aiplatform.organization.internal.domain.model.Department;
import cn.aiplatform.organization.internal.domain.model.OrganizationError;
import cn.aiplatform.organization.internal.domain.repository.DepartmentRepository;
import cn.aiplatform.organization.internal.infrastructure.persistence.entity.DepartmentEntity;
import cn.aiplatform.organization.internal.infrastructure.persistence.mapper.DepartmentMapper;
import cn.aiplatform.shared.error.BusinessException;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import java.util.List;
import org.springframework.stereotype.Repository;

/** Department 仓储的 MyBatis-Plus 实现；版本条件在数据库更新语句中执行。 */
@Repository
public class MybatisDepartmentRepository implements DepartmentRepository {
  /** 部门表的MyBatis-Plus映射，与机构实体独立。 */
  private final DepartmentMapper mapper;

  public MybatisDepartmentRepository(DepartmentMapper mapper) {
    this.mapper = mapper;
  }

  /**
   * 按标识读取权威记录，不存在返回空，由调用用例决定业务错误。
   *
   * @return 权威数据快照，不存在返回空。
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   */
  public Department find(String id) {
    return from(mapper.selectById(id));
  }

  /**
   * 有界读取结构校验所需集合，超过容量明确拒绝，不能静默截断。
   *
   * @return 符合当前容量限制的记录集合。
   */
  public List<Department> all() {
    var rows =
        mapper.selectList(
            new QueryWrapper<DepartmentEntity>()
                .orderByAsc("sort_order", "name", "id")
                .last("LIMIT 10001"));
    if (rows.size() > 10000)
      throw new BusinessException(OrganizationError.ORG_CAPACITY_LIMIT, "目录规模超过当前结构处理容量");
    return rows.stream().map(this::from).toList();
  }

  /**
   * 新增数据库记录，唯一和外键约束失败参与调用方事务回滚。
   *
   * @param value 已通过用例校验的部门快照；更新时包含递增后的版本。
   */
  public void insert(Department value) {
    mapper.insert(to(value));
  }

  /**
   * 根据对象标识及预期版本更新；影响行数不为1时抛出版本冲突。
   *
   * @param value 已通过用例校验的部门快照；更新时包含递增后的版本。
   * @param expectedVersion 条件更新使用的原始版本。
   */
  public void update(Department value, long expectedVersion) {
    if (mapper.update(
            to(value),
            new UpdateWrapper<DepartmentEntity>()
                .eq("id", value.id())
                .eq("version", expectedVersion))
        != 1) throw new BusinessException(OrganizationError.ORG_VERSION_CONFLICT, "数据已更新，请刷新后重试");
  }

  /**
   * 根据标识及版本删除已校验对象，引用检查必须在同一结构锁内完成。
   *
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   * @param expectedVersion 条件更新使用的原始版本。
   */
  public void delete(String id, long expectedVersion) {
    if (mapper.delete(
            new QueryWrapper<DepartmentEntity>().eq("id", id).eq("version", expectedVersion))
        != 1) throw new BusinessException(OrganizationError.ORG_VERSION_CONFLICT, "数据已更新，请刷新后重试");
  }

  private Department from(DepartmentEntity e) {
    return EntityMapping.from(e);
  }

  private DepartmentEntity to(Department value) {
    return EntityMapping.to(value);
  }
}
