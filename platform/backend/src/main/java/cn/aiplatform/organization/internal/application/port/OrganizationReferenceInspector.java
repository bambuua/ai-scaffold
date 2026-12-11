package cn.aiplatform.organization.internal.application.port;

import java.util.List;

/** 当前与历史引用检查端口；未知来源不能解释为零引用。 */
public interface OrganizationReferenceInspector {
  /**
   * 返回缺少可靠安装或引用证据的来源，不将未知当成无引用。
   *
   * @return 缺少可靠检查能力或证据的模块列表。
   */
  List<String> unknownReferenceSources();

  /**
   * 是否存在任意历史资源引用，包括已失效记录。
   *
   * @return 是否存在任何历史资源引用。
   * @param kind 机构或部门类型标识，必须来自允许的类型集合。
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   */
  boolean hasHistoricalReference(String kind, String id);

  /**
   * 是否存在当前有效引用，供停用检查使用。
   *
   * @return 是否存在当前仍有效的资源引用。
   * @param kind 机构或部门类型标识，必须来自允许的类型集合。
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   */
  boolean hasActiveReference(String kind, String id);
}
