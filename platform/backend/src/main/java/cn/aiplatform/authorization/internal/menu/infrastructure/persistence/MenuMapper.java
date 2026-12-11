package cn.aiplatform.authorization.internal.menu.infrastructure.persistence;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 菜单基础设施SQL边界，结构互斥与导航版本使用同一行。 */
@Mapper
public interface MenuMapper extends BaseMapper<MenuEntity> {
  /**
   * 锁定菜单版本。
   *
   * @return 当前版本
   */
  @Select("SELECT revision FROM sys_menu_state WHERE id=1 FOR UPDATE")
  long lockState();

  /**
   * 读取导航版本。
   *
   * @return 当前版本
   */
  @Select("SELECT revision FROM sys_menu_state WHERE id=1")
  long revision();

  /** 与业务写入同事务增加版本。 */
  @Update("UPDATE sys_menu_state SET revision=revision+1 WHERE id=1")
  void advance();

  /**
   * 返回节点的当前角色引用数。
   *
   * @param id 菜单ID
   * @return 引用数量
   */
  @Select("SELECT COUNT(*) FROM sys_role_menu WHERE menu_id=#{id}")
  long references(String id);
}
