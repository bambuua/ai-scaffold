package cn.aiplatform.authorization.internal.menu.domain;

/** 菜单节点类型；页面不能包含子页面，按钮必须是页面直属叶子。 */
public enum MenuType {
  DIRECTORY,
  PAGE,
  BUTTON
}
