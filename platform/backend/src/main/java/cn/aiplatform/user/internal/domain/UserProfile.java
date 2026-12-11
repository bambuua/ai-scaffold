package cn.aiplatform.user.internal.domain;

/** 用户资料值，不允许通过资料修改身份、组织和生命周期。 */
public record UserProfile(
    /** 显示姓名。 */
    String displayName,
    /** 可空工号。 */
    String employeeNo,
    /** 可空邮箱。 */
    String email,
    /** 可空联系电话。 */
    String phone,
    /** 可空说明。 */
    String description) {}
