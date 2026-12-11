package cn.aiplatform.organization.internal.infrastructure.adapter;

import cn.aiplatform.organization.internal.application.port.OrganizationDictionary;
import cn.aiplatform.organization.internal.domain.model.OrganizationKind;
import cn.aiplatform.organization.internal.infrastructure.persistence.mapper.OrganizationTechnicalMapper;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import org.springframework.stereotype.Component;

/** 字典检查与组织实体分离，配置类型不硬编码为不可扩展枚举。 */
@Component
public class MybatisOrganizationDictionary implements OrganizationDictionary {
  /** 当前启用字典的只读Mapper。 */
  private final OrganizationTechnicalMapper mapper;

  public MybatisOrganizationDictionary(OrganizationTechnicalMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public void validateType(String kind, String code) {
    if (code == null && OrganizationKind.DEPARTMENT.name().equals(kind)) return;
    if (code == null || mapper.validType(kind, code) != 1)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "请选择启用的组织类型");
  }
}
