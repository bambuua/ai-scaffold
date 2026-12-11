package cn.aiplatform.authorization.internal.rbac.interfaces.http;

import cn.aiplatform.authorization.internal.rbac.domain.RoleStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;

/** 角色写入HTTP白名单；资料版本与授权版本通过各自If-Match传递。 */
public final class RoleRequests {
  private RoleRequests() {}

  /** 空授权角色创建。 */
  public record Create(
      /** 永久编码。 */
      @NotBlank(message = "此项必填，不能只填写空格") @Pattern(regexp = "[a-z][a-z0-9._-]{2,63}") String code,
      /** 名称。 */
      @NotBlank(message = "此项必填，不能只填写空格") @Size(max = 64) String name,
      /** 可空说明。 */
      @Size(max = 500) String description,
      /** 同级顺序。 */
      @Min(0) @Max(99999) int sortOrder) {}

  /** 资料修改，不接受code/kind。 */
  public record Edit(
      /** 名称。 */
      @NotBlank(message = "此项必填，不能只填写空格") @Size(max = 64) String name,
      /** 说明。 */
      @Size(max = 500) String description,
      /** 顺序。 */
      @Min(0) @Max(99999) int sortOrder) {}

  /** 显式启停。 */
  public record Status(
      /** 新状态。 */
      @NotNull(message = "此项必填") RoleStatus status,
      /** 原因。 */
      @NotBlank(message = "此项必填，不能只填写空格") @Size(min = 2, max = 200) String reason) {}

  /** 删除原因。 */
  public record Reason(
      /** 原因。 */
      @NotBlank(message = "此项必填，不能只填写空格") @Size(min = 2, max = 200) String reason) {}

  /** 完整菜单与动作分别提交，不依赖前端树的隐式父子联动。 */
  public record Grants(
      /** 明确菜单ID。 */
      @NotNull(message = "此项必填") @Size(max = 1000)
          Set<@NotBlank(message = "此项必填，不能只填写空格") String> menuIds,
      /** 明确动作点。 */
      @NotNull(message = "此项必填") @Size(max = 500)
          Set<@NotBlank(message = "此项必填，不能只填写空格") String> permissionCodes,
      /** 原因。 */
      @NotBlank(message = "此项必填，不能只填写空格") @Size(min = 2, max = 200) String reason) {}

  /** 一个用户的完整普通角色集合。 */
  public record UserRoles(
      /** 普通角色集合，不能夹带管理员。 */
      @NotNull(message = "此项必填") @Size(max = 20)
          Set<@NotBlank(message = "此项必填，不能只填写空格") String> roleIds,
      /** 原因。 */
      @NotBlank(message = "此项必填，不能只填写空格") @Size(min = 2, max = 200) String reason) {}

  /** 成员批次。 */
  public record Members(
      /** 新增集合。 */
      @NotNull(message = "此项必填") @Size(max = 100)
          Set<@NotBlank(message = "此项必填，不能只填写空格") String> addUserIds,
      /** 撤销集合。 */
      @NotNull(message = "此项必填") @Size(max = 100)
          Set<@NotBlank(message = "此项必填，不能只填写空格") String> removeUserIds,
      /** 原因。 */
      @NotBlank(message = "此项必填，不能只填写空格") @Size(min = 2, max = 200) String reason) {}

  /** 高风险管理员专用动作。 */
  public record Administrator(
      /** 是否授予。 */
      @NotNull(message = "此项必填") Boolean granted,
      /** 原因。 */
      @NotBlank(message = "此项必填，不能只填写空格") @Size(min = 2, max = 200) String reason) {}
}
