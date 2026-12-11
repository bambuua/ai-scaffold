package cn.aiplatform.user.api;

/**
 * 用户组织或状态改变事件；仅在原事务成功时生效，普通资料编辑不发送。
 *
 * @param userId 稳定业务用户ID
 * @param accessVersion 变更后的访问版本
 */
public record UserAccessChanged(String userId, long accessVersion) {}
