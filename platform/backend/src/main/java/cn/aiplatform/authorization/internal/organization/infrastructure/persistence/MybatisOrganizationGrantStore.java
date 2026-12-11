package cn.aiplatform.authorization.internal.organization.infrastructure.persistence;

import cn.aiplatform.authorization.internal.organization.application.OrganizationGrantStore;
import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant;
import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant.Coverage;
import cn.aiplatform.authorization.internal.organization.domain.OrganizationGrant.OrgType;
import cn.aiplatform.shared.web.PageResult;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Repository;

/** 组织授予数据库适配。 */
@Repository
public class MybatisOrganizationGrantStore
    implements OrganizationGrantStore,
        cn.aiplatform.authorization.contract.OrganizationGrantReferences {
  @Override
  public boolean referenced(boolean department, String id) {
    return mapper.orgReferenced(department ? OrgType.DEPARTMENT : OrgType.INSTITUTION, id);
  }

  /** 授予映射及源端分页。 */
  private final OrganizationGrantMapper mapper;

  public MybatisOrganizationGrantStore(OrganizationGrantMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public PageResult<OrganizationGrant> page(OrgType type, String id, int number, int size) {
    var p = mapper.page(new Page<OrganizationGrant>(number, size), type, id);
    return new PageResult<>(p.getRecords(), p.getTotal(), number, size);
  }

  @Override
  public PageResult<Member> preview(
      OrgType type, String id, Coverage coverage, int number, int size) {
    var p = mapper.preview(new Page<Member>(number, size), type, id, coverage);
    return new PageResult<>(p.getRecords(), p.getTotal(), number, size);
  }

  @Override
  public OrganizationGrant find(String id) {
    return mapper.find(id);
  }

  @Override
  public void insert(OrganizationGrant grant) {
    mapper.insert(grant);
  }

  @Override
  public int update(OrganizationGrant grant, long expected) {
    return mapper.update(grant, expected);
  }

  @Override
  public int delete(String id, long expected) {
    return mapper.delete(id, expected);
  }

  @Override
  public boolean roleReferenced(String id) {
    return mapper.roleReferenced(id);
  }
}
