package cn.aiplatform.authorization.internal.menu.infrastructure;

import cn.aiplatform.authorization.internal.menu.application.MenuCatalog;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/** 读取随制品发行的同源页面清单，不在运行时执行远程配置。 */
@Component
public class PublishedMenuCatalog implements MenuCatalog {
  /** 初始化后固定的发行清单。 */
  private final List<PageSpec> pages;

  /** 对实际发行字节求摘要，与浏览器构建元信息核对。 */
  private final String digest;

  public PublishedMenuCatalog(
      ObjectMapper json, cn.aiplatform.authorization.contract.PermissionCatalog permissions)
      throws java.io.IOException {
    try (var stream =
        new ClassPathResource("authorization/pages.generated.json").getInputStream()) {
      var bytes = stream.readAllBytes();
      pages = List.of(json.readValue(bytes, PageSpec[].class));
      try {
        digest =
            java.util.HexFormat.of()
                .formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
      } catch (java.security.NoSuchAlgorithmException e) {
        throw new IllegalStateException("JDK缺少SHA-256", e);
      }
    }
    if (pages.stream().map(PageSpec::pageKey).distinct().count() != pages.size())
      throw new IllegalStateException("页面清单存在重复键");
    var actionKeys = new java.util.HashSet<String>();
    for (var page : pages) {
      if (!permissions.permissions().containsKey(page.permissionCode()))
        throw new IllegalStateException("页面引用未知读取权限：" + page.pageKey());
      for (var action : page.actions())
        if (!actionKeys.add(action.actionKey())
            || !permissions.permissions().containsKey(action.permissionCode()))
          throw new IllegalStateException("页面按钮重复或引用未知权限：" + action.actionKey());
    }
  }

  @Override
  public List<PageSpec> pages() {
    return pages;
  }

  @Override
  public String digest() {
    return digest;
  }
}
