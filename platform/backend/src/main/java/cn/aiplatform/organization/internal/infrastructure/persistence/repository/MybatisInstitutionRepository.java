package cn.aiplatform.organization.internal.infrastructure.persistence.repository;

import cn.aiplatform.organization.internal.domain.model.Institution;
import cn.aiplatform.organization.internal.domain.model.OrganizationError;
import cn.aiplatform.organization.internal.domain.repository.InstitutionRepository;
import cn.aiplatform.organization.internal.infrastructure.persistence.entity.InstitutionEntity;
import cn.aiplatform.organization.internal.infrastructure.persistence.mapper.InstitutionMapper;
import cn.aiplatform.shared.error.BusinessException;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import java.util.List;
import org.springframework.stereotype.Repository;

/** Institution 仓储的 MyBatis-Plus 实现；版本条件在数据库更新语句中执行。 */
@Repository
public class MybatisInstitutionRepository implements InstitutionRepository {
  /** 机构表的MyBatis-Plus映射，仅用于基础设施存取。 */
  private final InstitutionMapper mapper;

  public MybatisInstitutionRepository(InstitutionMapper mapper) {
    this.mapper = mapper;
  }

  /**
   * 按标识读取权威记录，不存在返回空，由调用用例决定业务错误。
   *
   * @return 权威数据快照，不存在返回空。
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   */
  public Institution find(String id) {
    return from(mapper.selectById(id));
  }

  /**
   * 有界读取结构校验所需集合，超过容量明确拒绝，不能静默截断。
   *
   * @return 符合当前容量限制的记录集合。
   */
  public List<Institution> all() {
    var rows =
        mapper.selectList(
            new QueryWrapper<InstitutionEntity>()
                .orderByAsc("sort_order", "name", "id")
                .last("LIMIT 10001"));
    if (rows.size() > 10000)
      throw new BusinessException(OrganizationError.ORG_CAPACITY_LIMIT, "目录规模超过当前结构处理容量");
    return rows.stream().map(this::from).toList();
  }

  /**
   * 新增数据库记录，唯一和外键约束失败参与调用方事务回滚。
   *
   * @param value 已通过用例校验的机构快照；更新时包含递增后的版本。
   */
  public void insert(Institution value) {
    mapper.insert(to(value));
  }

  /**
   * 根据对象标识及预期版本更新；影响行数不为1时抛出版本冲突。
   *
   * @param value 已通过用例校验的机构快照；更新时包含递增后的版本。
   * @param expectedVersion 条件更新使用的原始版本。
   */
  public void update(Institution value, long expectedVersion) {
    if (mapper.update(
            to(value),
            new UpdateWrapper<InstitutionEntity>()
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
            new QueryWrapper<InstitutionEntity>().eq("id", id).eq("version", expectedVersion))
        != 1) throw new BusinessException(OrganizationError.ORG_VERSION_CONFLICT, "数据已更新，请刷新后重试");
  }

  private Institution from(InstitutionEntity e) {
    return EntityMapping.from(e);
  }

  private InstitutionEntity to(Institution value) {
    return EntityMapping.to(value);
  }
}
