package cn.aiplatform.authorization.internal.rbac.interfaces.http;

import cn.aiplatform.authorization.internal.rbac.domain.Role;

/** 只返回允许公开的角色资料，不将持久化实体作为HTTP返回。 */
public record RoleView(
    /** 稳定ID。 */
    String id,
    /** 永久代码。 */
    String code,
    /** 显示名称。 */
    String name,
    /** 说明，可空。 */
    String description,
    /** CUSTOM/BUILTIN。 */
    String kind,
    /** ENABLED/DISABLED。 */
    String status,
    /** 同级顺序。 */
    int sortOrder,
    /** 当前关联人数。 */
    long memberCount,
    /** 资料版本，不等于授权版本。 */
    long version,
    /** 更新时间，ISO8601 UTC。 */
    String updatedAt) {
  /**
   * 转换角色投影。
   *
   * @param r 角色领域快照
   * @param count 当前成员数
   * @return HTTP资料
   */
  public static RoleView of(Role r, long count) {
    return new RoleView(
        r.id(),
        r.code(),
        r.name(),
        r.description(),
        r.kind().name(),
        r.status().name(),
        r.sortOrder(),
        count,
        r.version(),
        r.updatedAt() == null ? null : r.updatedAt().atOffset(java.time.ZoneOffset.UTC).toString());
  }
}
