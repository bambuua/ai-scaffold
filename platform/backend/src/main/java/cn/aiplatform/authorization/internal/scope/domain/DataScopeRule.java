package cn.aiplatform.authorization.internal.scope.domain;

import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import java.util.UUID;

/** 一个资源类型上的正向授权规则，由角色及精确接口决定能否使用。 */
public record DataScopeRule(
    /** 受保护资源类型。 */
    ResourceType resourceType,
    /** 范围来源。 */
    ScopeKind scopeKind,
    /** 显式对象ID，动态归属规则使用空串。 */
    String anchorId,
    /** 是否沿该锚点所在层级展开。 */
    boolean includeDescendants) {

  /** 规则持久化前校验资源与来源的组合，不接受任意查询表达式。 */
  public DataScopeRule {
    if (resourceType == null || scopeKind == null) invalid();
    anchorId = anchorId == null ? "" : anchorId;
    boolean explicit =
        switch (scopeKind) {
          case INSTITUTION, DEPARTMENT, INSTANCE -> true;
          default -> false;
        };
    if (explicit) {
      try {
        if (!UUID.fromString(anchorId).toString().equals(anchorId)) invalid();
      } catch (IllegalArgumentException error) {
        invalid();
      }
    } else if (!anchorId.isEmpty()) invalid();
    if (resourceType == ResourceType.INSTITUTION
            && (scopeKind == ScopeKind.OWN_DEPARTMENT || scopeKind == ScopeKind.DEPARTMENT)
        || scopeKind == ScopeKind.SELF && resourceType != ResourceType.USER
        || scopeKind == ScopeKind.INSTANCE && resourceType != ResourceType.USER
        || includeDescendants && (scopeKind == ScopeKind.SELF || scopeKind == ScopeKind.INSTANCE))
      invalid();
  }

  private static void invalid() {
    throw new BusinessException(CommonCode.VALIDATION_ERROR, "资源类型、范围来源或锚点不匹配");
  }

  /** 已设计的数据范围资源，具体接口仅在接入后可调用。 */
  public enum ResourceType {
    INSTITUTION("机构"),
    DEPARTMENT("部门"),
    USER("用户");

    /** 管理界面展示的业务资源名称。 */
    private final String label;

    ResourceType(String label) {
      this.label = label;
    }

    /**
     * @return 资源中文名称
     */
    public String label() {
      return label;
    }
  }

  /** 动态归属与显式目标采用独立语义。 */
  public enum ScopeKind {
    SELF,
    OWN_INSTITUTION,
    OWN_DEPARTMENT,
    INSTITUTION,
    DEPARTMENT,
    INSTANCE
  }
}
