package cn.aiplatform.authorization.internal.menu.application;

import cn.aiplatform.authorization.internal.menu.domain.MenuNode;
import cn.aiplatform.authorization.internal.menu.domain.MenuStatus;
import cn.aiplatform.authorization.internal.menu.domain.MenuType;
import cn.aiplatform.shared.web.PageResult;
import java.util.List;

/** 菜单权威存取端口，不向应用层暴露SQL/Mapper。 */
public interface MenuStore {
  /** 锁定菜单结构版本，必须在写事务内先调用。 */
  void lock();

  /**
   * 读取当前版本。
   *
   * @return 导航版本
   */
  long revision();

  /** 增加已发生变更的导航版本。 */
  void advance();

  /**
   * 查询未删除节点。
   *
   * @param id 节点ID
   * @return 快照或空
   */
  MenuNode find(String id);

  /**
   * 获取有界的全部未删除节点，用于树规则及导航。
   *
   * @return 最多1000节点
   */
  List<MenuNode> all();

  /**
   * 执行数据库分页。
   *
   * @param filter 已校验筛选
   * @return 精确COUNT与LIMIT结果
   */
  PageResult<MenuNode> page(Filter filter);

  /**
   * 插入节点；唯一冲突由公共异常边界处理。
   *
   * @param node 新节点
   */
  void insert(MenuNode node);

  /**
   * 按版本更新节点。
   *
   * @param node 新快照
   * @param expectedVersion 原版本
   */
  void update(MenuNode node, long expectedVersion);

  /**
   * 逻辑删除，不释放编码/页面/动作唯一性。
   *
   * @param id 节点ID
   * @param expectedVersion 原版本
   */
  void delete(String id, long expectedVersion);

  /**
   * 当前阶段的角色引用数；F04上线由角色权威表检查。
   *
   * @param id 节点ID
   * @return 当前引用数
   */
  long references(String id);

  /** 查询条件，DIRECT只查直属节点，GLOBAL只计匹配节点。 */
  record Filter(
      /** 父节点或根。 */
      String parentId,
      /** 全局搜索标志。 */
      boolean global,
      /** 名称/编码关键词，可空。 */
      String keyword,
      /** 类型，可空。 */
      MenuType type,
      /** 状态，可空。 */
      MenuStatus status,
      /** 从1开始的页码。 */
      int pageNum,
      /** 每页1至100。 */
      int pageSize,
      /** 仅目录与页面，数据库排除按钮后计数分页。 */
      boolean layout) {
    public Filter(
        String parentId,
        boolean global,
        String keyword,
        MenuType type,
        MenuStatus status,
        int pageNum,
        int pageSize) {
      this(parentId, global, keyword, type, status, pageNum, pageSize, false);
    }
  }
}
