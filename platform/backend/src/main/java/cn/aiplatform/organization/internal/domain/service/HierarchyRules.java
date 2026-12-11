package cn.aiplatform.organization.internal.domain.service;

import cn.aiplatform.organization.internal.domain.model.OrganizationError;
import cn.aiplatform.organization.internal.domain.model.OrganizationStatus;
import cn.aiplatform.shared.error.BusinessException;
import java.util.HashSet;
import java.util.function.Function;

/** 祖先链纯业务规则；加载方式由调用方提供，领域不访问数据库。 */
public final class HierarchyRules {
  private HierarchyRules() {}

  public record Ancestor(
      String id, String parentId, String institutionId, OrganizationStatus status) {}

  /**
   * 校验祖先链全部启用、无环且部门不跨机构。
   *
   * @param self 当前节点；新建时为空
   * @param parent 目标上级；空表示根节点
   * @param institution 部门所属机构；校验机构树时为空
   * @param loader 按稳定标识读取祖先的只读端口
   */
  public static void validate(
      String self, String parent, String institution, Function<String, Ancestor> loader) {
    var visited = new HashSet<String>();
    String cursor = parent;
    while (cursor != null) {
      // 历史脏数据也可能成环，不能只检查目标是否等于当前节点。
      if (cursor.equals(self) || !visited.add(cursor))
        throw new BusinessException(OrganizationError.ORG_CYCLE, "不能选择自身或下级作为上级");
      Ancestor node = loader.apply(cursor);
      if (node == null)
        throw new BusinessException(OrganizationError.ORG_PARENT_NOT_FOUND, "上级组织不存在");
      if (institution != null && !institution.equals(node.institutionId()))
        throw new BusinessException(OrganizationError.ORG_CROSS_INSTITUTION, "上级部门必须属于同一机构");
      if (!OrganizationStatus.ACTIVE.equals(node.status()))
        throw new BusinessException(OrganizationError.ORG_PARENT_DISABLED, "上级组织已停用");
      cursor = node.parentId();
    }
  }

  /**
   * 写操作必须与调用方读到的版本一致，禁止静默覆盖。
   *
   * @param expected 调用方读取的预期版本。
   * @param actual 当前权威数据版本。
   */
  public static void version(long expected, long actual) {
    if (expected != actual)
      throw new BusinessException(OrganizationError.ORG_VERSION_CONFLICT, "数据已更新，请刷新后重试");
  }
}
