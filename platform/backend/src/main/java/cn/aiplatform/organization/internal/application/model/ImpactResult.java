package cn.aiplatform.organization.internal.application.model;

import java.util.List;

/** 操作前的可见影响；执行时仍须在事务内重新检查。 */
public record ImpactResult(
    /** 当前预览是否满足执行条件，写入阶段仍需重验。 */
    boolean canProceed,
    /** 可展示的阻断依赖及数量。 */
    List<Dependency> visibleDependencies,
    /** 是否有不可展示详情的受限依赖，不得当作无引用。 */
    boolean restrictedDependency,
    /** 状态未知的引用来源；非空时阻断受影响操作。 */
    List<String> unknown) {
  /** 单一引用类别的可见计数。 */
  public record Dependency(
      /** 稳定依赖类别标识。 */
      String type,
      /** 当前可见引用数量。 */
      long count) {}
}
