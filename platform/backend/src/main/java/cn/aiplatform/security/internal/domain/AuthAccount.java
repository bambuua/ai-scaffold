package cn.aiplatform.security.internal.domain;

import java.time.LocalDateTime;
import lombok.Builder;

/** AuthAccount业务快照，与持久化实体分离；秘密字段只在受控服务内部使用。 */
@Builder(toBuilder = true)
public record AuthAccount(
    /** 认证ID。 */
    String id,
    /** 身份域。 */
    SubjectKind subjectKind,
    /** 业务用户ID或原引导用户名。 */
    String subjectId,
    /** 仅普通用户编码密码，禁止回显。 */
    String passwordHash,
    /** 本地凭据状态。 */
    PasswordState passwordState,
    /** 凭据撤销版本。 */
    long authEpoch,
    /** 失败次数。 */
    int failedCount,
    /** 失败窗口起点。 */
    LocalDateTime failureWindowStarted,
    /** 临时锁定截止。 */
    LocalDateTime lockedUntil,
    /** 最近改密时间。 */
    LocalDateTime passwordChangedAt,
    /** 管理并发版本。 */
    long version) {
  @Override
  public String toString() {
    return "AuthAccount[id="
        + id
        + ", subjectKind="
        + subjectKind
        + ", passwordState="
        + passwordState
        + "]";
  }
}
