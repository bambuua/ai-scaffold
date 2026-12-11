package cn.aiplatform.user.internal.domain;

/** 用户动作的稳定事件名，公共审计及outbox共用。 */
public enum UserAction {
  CREATED("created"),
  PROFILE_UPDATED("profile-updated"),
  ORGANIZATION_CHANGED("organization-changed"),
  DISABLED("disabled"),
  ENABLED("enabled"),
  CLOSED("closed");

  /** 已发布事件动作名，不能随展示文案变化。 */
  private final String eventName;

  UserAction(String eventName) {
    this.eventName = eventName;
  }

  /**
   * 返回已发布的事件动作名。
   *
   * @return 稳定动作标识
   */
  public String eventName() {
    return eventName;
  }
}
