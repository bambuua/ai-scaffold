package cn.aiplatform.organization.internal.application.port;

import cn.aiplatform.organization.internal.domain.model.OrganizationAction;

/** 组织变更的审计与可靠事件端口；实现必须参与调用方事务。 */
public interface OrganizationMutationRecorder {
  /**
   * 业务前后快照脱敏后同事务追加审计和outbox，提交后才记成功日志。
   *
   * @param kind 机构或部门类型标识，必须来自允许的类型集合。
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   * @param version 对象版本，写指令取预期值，变更记录取成功后的新值。
   * @param action 本次组织变更动作，使用固定动作枚举。
   * @param before 变更前快照，新建时为空，不覆盖历史事实。
   * @param after 变更后快照，删除时为空，写审计前须脱敏。
   * @param reason 可空操作原因，仅用于受控业务审计，不写入运行日志。
   */
  void changed(
      String kind,
      String id,
      long version,
      OrganizationAction action,
      Object before,
      Object after,
      String reason);

  /**
   * 记录没有人工原因的创建、编辑、移动或删除。
   *
   * @param kind 机构或部门类型标识
   * @param id 本次变更对象ID
   * @param version 变更后的版本
   * @param action 固定业务动作
   * @param before 变更前快照，新建时为空
   * @param after 变更后快照，删除时为空
   */
  default void changed(
      String kind,
      String id,
      long version,
      OrganizationAction action,
      Object before,
      Object after) {
    changed(kind, id, version, action, before, after, null);
  }
}
