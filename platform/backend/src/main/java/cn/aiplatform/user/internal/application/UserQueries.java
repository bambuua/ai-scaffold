package cn.aiplatform.user.internal.application;

import cn.aiplatform.organization.api.OrganizationDirectory;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.web.PageResult;
import cn.aiplatform.user.internal.domain.UserAccount;
import cn.aiplatform.user.internal.domain.UserError;
import cn.aiplatform.user.internal.domain.UserStatus;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 只读查询与筛选组合校验，保持数据库分页。 */
@Service
@Transactional(readOnly = true)
public class UserQueries {
  /** 用户存储端口。 */
  private final UserStore store;

  /** 查询归属组合校验，不要求组织启用。 */
  private final OrganizationDirectory organizations;

  public UserQueries(UserStore store, OrganizationDirectory organizations) {
    this.store = store;
    this.organizations = organizations;
  }

  /**
   * 获取用户详情。
   *
   * @param id 用户ID
   * @return 权威快照
   */
  public UserAccount detail(String id) {
    var a = store.findVisible(id);
    if (a == null) throw new BusinessException(UserError.USER_NOT_FOUND, "用户不存在");
    return a;
  }

  /**
   * 列表筛选组合检查后执行数据库分页。
   *
   * @param f 筛选
   * @return 当前页及总数
   */
  public PageResult<UserAccount> page(UserFilter f) {
    pageBounds(f.pageNum(), f.pageSize());
    if (f.keyword() != null && f.keyword().length() > 100)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "关键词最多100字");
    if (f.departmentId() != null && (f.directOnly() || f.institutionId() == null))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "部门筛选需选择机构，且不能与机构直属同时设置");
    if (f.status() != null)
      try {
        UserStatus.valueOf(f.status());
      } catch (IllegalArgumentException e) {
        throw new BusinessException(CommonCode.VALIDATION_ERROR, "用户状态无效");
      }
    if (f.departmentId() != null
        && !organizations.containsDepartment(f.institutionId(), f.departmentId()))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "部门不属于所选机构");
    return store.page(f);
  }

  /**
   * 查询不可变归属历史，先校验用户存在。
   *
   * @param id 用户ID
   * @param pageNum 页码
   * @param pageSize 每页数量
   * @return 历史页
   */
  public PageResult<Map<String, Object>> history(String id, int pageNum, int pageSize) {
    detail(id);
    pageBounds(pageNum, pageSize);
    return store.history(id, pageNum, pageSize);
  }

  private void pageBounds(int number, int size) {
    if (number < 1 || size < 1 || size > 100)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "页码须大于0，每页1至100条");
  }
}
