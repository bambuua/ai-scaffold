package cn.aiplatform.organization.internal.infrastructure.adapter;

import cn.aiplatform.organization.internal.application.port.OrganizationCodeRegistry;
import cn.aiplatform.organization.internal.infrastructure.persistence.mapper.OrganizationTechnicalMapper;
import org.springframework.stereotype.Component;

/** 编码墓碑登记适配，不承担组织层级或审计职责。 */
@Component
public class MybatisOrganizationCodes implements OrganizationCodeRegistry {
  /** 编码唯一登记的持久化能力。 */
  private final OrganizationTechnicalMapper mapper;

  public MybatisOrganizationCodes(OrganizationTechnicalMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public void reserveCode(String kind, String code) {
    mapper.reserve(kind, code);
  }
}
