package cn.aiplatform.organization.internal.infrastructure.adapter;

import cn.aiplatform.organization.internal.application.port.OrganizationReferenceInspector;
import cn.aiplatform.organization.internal.infrastructure.persistence.mapper.OrganizationTechnicalMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 引用检查只负责历史/当前引用和安装证据，不向调用方返回敏感资源明细。 */
@Component
public class MybatisOrganizationReferences implements OrganizationReferenceInspector {
  /** 安装声明与真实数据库元数据的受控查询端口。 */
  private final OrganizationTechnicalMapper mapper;

  /** 用户当前及历史归属公开能力。 */
  private final cn.aiplatform.user.api.UserMembership members;

  public MybatisOrganizationReferences(
      OrganizationTechnicalMapper mapper, cn.aiplatform.user.api.UserMembership members) {
    this.mapper = mapper;
    this.members = members;
  }

  /**
   * 缺少可靠安装或引用证据的来源列表。
   *
   * @return 缺少可靠安装或引用证据的来源列表。
   */
  public List<String> unknownReferenceSources() {
    var states = mapper.moduleStates();
    var tables = mapper.tables();
    var unknown = new ArrayList<String>();
    Map<String, List<String>> modules =
        Map.of(
            "identity",
            List.of("sys_user", "sys_user_org_history"),
            "asset",
            List.of("sys_asset", "asset"),
            "engineering",
            List.of("sys_engineering", "engineering"),
            "connector",
            List.of("sys_connector", "connector_instance"));
    modules.forEach(
        (name, possibleTables) -> {
          if ("identity".equals(name)
              && states.contains("identity:INSTALLED:F02_V1")
              && tables.containsAll(possibleTables)) return;
          if (!states.contains(name + ":NOT_INSTALLED:F01_ONLY_V3")
              || possibleTables.stream().anyMatch(tables::contains)) unknown.add(name);
        });
    return unknown;
  }

  /**
   * 判断仍有效的业务引用，作为停用的阻断条件。
   *
   * @return 是否存在当前有效引用。
   * @param kind 机构或部门固定类型，必须来自允许集合。
   * @param id 稳定对象或任务标识，不存在或不可见应拒绝。
   */
  public boolean hasActiveReference(String kind, String id) {
    return mapper.activeReferences(kind, id) > 0 || members.referenced(kind, id, false);
  }

  /**
   * 判断包括失效记录的历史引用，作为删除的阻断条件。
   *
   * @return 是否存在包括失效记录的历史引用。
   * @param kind 机构或部门固定类型，必须来自允许集合。
   * @param id 稳定对象或任务标识，不存在或不可见应拒绝。
   */
  public boolean hasHistoricalReference(String kind, String id) {
    return mapper.references(kind, id) > 0 || members.referenced(kind, id, true);
  }
}
