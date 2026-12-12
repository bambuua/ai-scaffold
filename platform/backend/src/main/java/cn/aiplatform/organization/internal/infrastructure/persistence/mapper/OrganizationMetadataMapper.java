package cn.aiplatform.organization.internal.infrastructure.persistence.mapper;

import cn.aiplatform.organization.internal.application.model.DictionaryOption;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/** 只读元数据 SQL，输出有类型的审计和字典投影。 */
@Mapper
public interface OrganizationMetadataMapper {
  /**
   * 读取组织类型字典及启停状态。
   *
   * @return 含历史条目的类型字典选项
   */
  @Select(
      """
      SELECT kind,code,label,enabled FROM sys_org_dictionary
      WHERE deleted_at IS NULL AND kind IN ('INSTITUTION','DEPARTMENT') ORDER BY kind,sort_order,code
      """)
  List<DictionaryOption> dictionaries();

  /**
   * 统计待消费事件，不能将PENDING误示为已通知成功。
   *
   * @return 尚未被下游消费的事件数量。
   */
  @Select("SELECT COUNT(*) FROM sys_outbox WHERE status='PENDING'")
  long pendingEvents();
}
