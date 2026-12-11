package cn.aiplatform.authorization.internal.menu.interfaces.http;

import cn.aiplatform.authorization.internal.menu.domain.MenuStatus;
import cn.aiplatform.authorization.internal.menu.domain.MenuType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 菜单HTTP写入白名单；创建/资料/移动/状态分别校验，拒绝越权字段。 */
public final class MenuRequests {
  private MenuRequests() {}

  /** 仅允许新增所需字段，不能传入protectedNode或权限点。 */
  public record Create(
      /** 永久编码。 */
      @Pattern(regexp = "[a-z][a-z0-9._-]{2,63}", message = "须为3—64位小写英文开头的编码") String code,
      /** 中文显示名称。 */
      @NotBlank(message = "此项必填，不能只填写空格") @Size(max = 64) String name,
      /** 类型，创建后固定。 */
      @NotNull(message = "此项必填") MenuType type,
      /** 直属上级，可空。 */
      String parentId,
      /** 页面键，仅页面。 */
      @Size(max = 64) String pageKey,
      /** 按钮动作键，仅按钮。 */
      @Size(max = 96) String actionKey,
      /** 图标白名单键，可空。 */
      @Size(max = 64) String iconKey,
      /** 同级顺序。 */
      @Min(0) @Max(99999) int sortOrder,
      /** 新建显式状态。 */
      @NotNull(message = "此项必填") MenuStatus status,
      /** 是否仅隐藏展示。 */
      boolean hidden,
      /** 说明，可空。 */
      @Size(max = 500) String description,
      /** PAGE站内地址。 */
      @Size(max = 128) String routePath) {}

  /** 可编辑展示字段，不混入层级、状态及身份。 */
  public record Edit(
      /** 名称。 */
      @NotBlank(message = "此项必填，不能只填写空格") @Size(max = 64) String name,
      /** 图标，可空。 */
      @Size(max = 64) String iconKey,
      /** 顺序。 */
      @Min(0) @Max(99999) int sortOrder,
      /** 显示状态。 */
      boolean hidden,
      /** 说明，可空。 */
      @Size(max = 500) String description,
      /** PAGE站内地址，可空表示不修改。 */
      @Size(max = 128) String routePath) {}

  /** 层级调整。 */
  public record Move(
      /** 新父节点，根为空。 */
      String parentId,
      /** 必需原因。 */
      @NotBlank(message = "此项必填，不能只填写空格") @Size(min = 2, max = 200) String reason) {}

  /** 显式启停。 */
  public record Status(
      /** 新状态。 */
      @NotNull(message = "此项必填") MenuStatus status,
      /** 原因。 */
      @NotBlank(message = "此项必填，不能只填写空格") @Size(min = 2, max = 200) String reason) {}

  /** 删除原因，放请求体而非URL。 */
  public record Reason(
      /** 原因。 */
      @NotBlank(message = "此项必填，不能只填写空格") @Size(min = 2, max = 200) String reason) {}
}
