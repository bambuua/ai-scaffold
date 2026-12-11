package cn.aiplatform.authorization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cn.aiplatform.authorization.internal.menu.domain.MenuNode;
import cn.aiplatform.authorization.internal.menu.domain.MenuRules;
import cn.aiplatform.authorization.internal.menu.domain.MenuStatus;
import cn.aiplatform.authorization.internal.menu.domain.MenuType;
import cn.aiplatform.shared.error.BusinessException;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 树不变量异常用例先覆盖，不能只看前端TreeSelect禁选。 */
class MenuRulesTest {
  private MenuNode node(String id, String parent, MenuType type, MenuStatus status) {
    return new MenuNode(
        id, id, id, type, parent, null, null, null, null, 0, status, false, null, false, 1, null,
        "test");
  }

  @Test
  void rootAndProperPageButtonAreAccepted() {
    var directory = node("directory", null, MenuType.DIRECTORY, MenuStatus.ENABLED);
    var page = node("page", "directory", MenuType.PAGE, MenuStatus.ENABLED);
    MenuRules.validateTree(
        List.of(directory, page), node("button", "page", MenuType.BUTTON, MenuStatus.ENABLED));
  }

  @Test
  void selfAndDescendantMovesCannotFormCycle() {
    var a = node("a", null, MenuType.DIRECTORY, MenuStatus.ENABLED);
    var b = node("b", "a", MenuType.DIRECTORY, MenuStatus.ENABLED);
    assertThatThrownBy(
            () ->
                MenuRules.validateTree(
                    List.of(a, b), node("a", "b", MenuType.DIRECTORY, MenuStatus.ENABLED)))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("下级");
    assertThatThrownBy(
            () ->
                MenuRules.validateTree(
                    List.of(a), node("a", "a", MenuType.DIRECTORY, MenuStatus.ENABLED)))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void invalidParentKindsAndMissingParentAreRejected() {
    var page = node("page", null, MenuType.PAGE, MenuStatus.ENABLED);
    assertThatThrownBy(
            () ->
                MenuRules.validateTree(
                    List.of(page), node("child", "page", MenuType.PAGE, MenuStatus.ENABLED)))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(
            () ->
                MenuRules.validateTree(
                    List.of(), node("button", null, MenuType.BUTTON, MenuStatus.ENABLED)))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(
            () ->
                MenuRules.validateTree(
                    List.of(), node("page", "missing", MenuType.PAGE, MenuStatus.ENABLED)))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void movingSubtreeMustCountAllDescendantDepths() {
    var nodes = new java.util.ArrayList<MenuNode>();
    String parent = null;
    for (int i = 0; i < 6; i++) {
      var n = node("n" + i, parent, MenuType.DIRECTORY, MenuStatus.ENABLED);
      nodes.add(n);
      parent = n.id();
    }
    assertThatThrownBy(
            () ->
                MenuRules.validateTree(
                    nodes, node("extra", parentOf(nodes), MenuType.PAGE, MenuStatus.ENABLED)))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("6层");
  }

  private String parentOf(List<MenuNode> nodes) {
    return nodes.get(nodes.size() - 1).id();
  }

  @Test
  void disabledAncestorMakesEnabledDescendantIneffective() {
    var directory = node("a", null, MenuType.DIRECTORY, MenuStatus.DISABLED);
    var page = node("b", "a", MenuType.PAGE, MenuStatus.ENABLED);
    assertThat(MenuRules.enabled(page, java.util.Map.of("a", directory, "b", page))).isFalse();
    assertThatThrownBy(() -> MenuRules.validateTree(List.of(directory), page))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void capacityCannotSilentlyTruncateNavigation() {
    var nodes =
        java.util.stream.IntStream.range(0, 1000)
            .mapToObj(i -> node("n" + i, null, MenuType.DIRECTORY, MenuStatus.ENABLED))
            .toList();
    assertThatThrownBy(
            () ->
                MenuRules.validateTree(
                    nodes, node("extra", null, MenuType.PAGE, MenuStatus.ENABLED)))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("1000");
  }
}
