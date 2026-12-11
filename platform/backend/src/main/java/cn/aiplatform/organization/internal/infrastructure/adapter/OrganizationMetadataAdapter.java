package cn.aiplatform.organization.internal.infrastructure.adapter;

import cn.aiplatform.organization.internal.application.model.DictionaryOption;
import cn.aiplatform.organization.internal.application.port.OrganizationMetadata;
import cn.aiplatform.organization.internal.infrastructure.persistence.mapper.OrganizationMetadataMapper;
import java.util.List;
import org.springframework.stereotype.Component;

/** 元数据查询的数据库适配，限制审计一次返回数量。 */
@Component
public class OrganizationMetadataAdapter implements OrganizationMetadata {
  /** 只读字典、审计和待消费事件统计映射。 */
  private final OrganizationMetadataMapper mapper;

  public OrganizationMetadataAdapter(OrganizationMetadataMapper mapper) {
    this.mapper = mapper;
  }

  /**
   * 读取当前启用的组织类型字典，不在用例硬编码类型值。
   *
   * @return 当前启用的类型字典列表。
   */
  public List<DictionaryOption> dictionaries() {
    return mapper.dictionaries();
  }

  /**
   * 统计待消费事件，不能将PENDING误示为已通知成功。
   *
   * @return 尚未被下游消费的事件数量。
   */
  public long pendingEvents() {
    return mapper.pendingEvents();
  }
}
