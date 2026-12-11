package cn.aiplatform.authorization.internal.resource.domain;

/** 从实际MVC登记的接口；路径及安全边界不能通过管理页面伪造。 */
public record ApiResource(
    /** 精确接口的稳定ID。 */
    String id,
    /** HTTP方法。 */
    String method,
    /** MVC路径模板。 */
    String path,
    /** 代码声明的中文用途。 */
    String name,
    /** 编译期业务动作边界。 */
    String permissionCode,
    /** 管理员是否启用该接口。 */
    boolean enabled) {}
