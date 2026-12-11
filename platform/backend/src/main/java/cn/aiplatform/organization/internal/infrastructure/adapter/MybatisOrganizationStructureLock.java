package cn.aiplatform.organization.internal.infrastructure.adapter;

import cn.aiplatform.organization.internal.application.port.OrganizationStructureLock;
import cn.aiplatform.organization.internal.infrastructure.persistence.mapper.OrganizationTechnicalMapper;
import org.springframework.stereotype.Component;

/** 结构锁和修订号适配，事务边界仍由应用用例负责。 */
@Component
public class MybatisOrganizationStructureLock implements OrganizationStructureLock {
  /** 只用于结构行锁与版本SQL的Mapper。 */
  private final OrganizationTechnicalMapper mapper;

  public MybatisOrganizationStructureLock(OrganizationTechnicalMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public void lock() {
    mapper.lock();
  }

  @Override
  public long revision() {
    return mapper.revision();
  }

  @Override
  public void bumpRevision() {
    mapper.bump();
  }
}
