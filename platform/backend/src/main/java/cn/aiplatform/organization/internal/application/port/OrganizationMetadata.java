package cn.aiplatform.organization.internal.application.port;

import cn.aiplatform.organization.internal.application.model.DictionaryOption;
import java.util.List;

/** 字典和操作记录查询端口，应用与 HTTP 不接触数据库映射。 */
public interface OrganizationMetadata {
  /**
   * 读取启用的类型字典，历史禁用类型仍保留在业务记录中。
   *
   * @return 当前启用的字典选项列表。
   */
  List<DictionaryOption> dictionaries();

  /**
   * 统计尚未投递的组织事件，不把待消费状态展示为已通知成功。
   *
   * @return 尚未被下游消费的事件数。
   */
  long pendingEvents();
}
