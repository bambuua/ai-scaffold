package cn.aiplatform.authorization.internal.resource.application;

import cn.aiplatform.authorization.internal.resource.domain.ApiResource;
import cn.aiplatform.shared.web.PageResult;
import java.util.List;
import java.util.Set;

/** 接口目录及独立关系的存取端口，SQL集中在基础设施层。 */
public interface ResourceStore {
  /**
   * @return 锁定后的首次迁移状态
   */
  boolean initialized();

  /** 标记首次等价迁移完成。 */
  void initializedComplete();

  /**
   * @param value 新接口，不覆盖已有状态
   */
  void register(ApiResource value);

  /**
   * @param userId 可信用户ID
   * @return 有效角色明确授予的方法与路径模板，供界面显示
   */
  Set<String> grantedEndpoints(String userId);

  /** 根据原动作集合首次补齐接口关系，后续启动不再自动授予。 */
  void migrateLegacy();

  /**
   * @return 有界接口目录
   */
  List<ApiResource> all();

  /**
   * @param keyword 名称或路径
   * @param pageNum 页码
   * @param pageSize 条数
   * @return 数据库精确分页
   */
  PageResult<ApiResource> page(String keyword, int pageNum, int pageSize);

  /**
   * @param roleId 角色ID
   * @return 明确接口ID
   */
  Set<String> roleApis(String roleId);

  /**
   * @param menuId 菜单ID
   * @return 建议关联接口ID
   */
  Set<String> menuApis(String menuId);

  /**
   * @return 一次读取全部节点的建议关联，避免按节点重复查询
   */
  java.util.Map<String, Set<String>> menuBindings();

  /**
   * @param roleId 角色ID
   * @param values 完整接口集合
   */
  void replaceRoleApis(String roleId, Set<String> values);

  /**
   * @param menuId 菜单ID
   * @param values 完整建议集合
   */
  void replaceMenuApis(String menuId, Set<String> values);

  /**
   * @param userId 用户ID
   * @param method HTTP方法
   * @param path MVC模板
   * @return 启用角色是否明确持有接口
   */
  boolean allowed(String userId, String method, String path);
}
