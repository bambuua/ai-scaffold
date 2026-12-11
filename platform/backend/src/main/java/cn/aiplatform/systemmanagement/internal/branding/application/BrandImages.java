package cn.aiplatform.systemmanagement.internal.branding.application;

import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.SETTINGS_WRITE;

import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ActionGuard;
import cn.aiplatform.systemmanagement.internal.branding.domain.BrandSlot;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 品牌配置的版本化替换、恢复和公开读取。 */
@Service
public class BrandImages {
  /** 当前品牌状态和媒体存储。 */
  private final BrandStore store;

  /** 配置管理写权限。 */
  private final ActionGuard actions;

  /** 公共审计。 */
  private final AuditTrail audit;

  /**
   * @param store 图片存储
   * @param actions 权限检查
   * @param audit 公共审计
   */
  public BrandImages(BrandStore store, ActionGuard actions, AuditTrail audit) {
    this.store = store;
    this.actions = actions;
    this.audit = audit;
  }

  /** 公开目录限两种已声明用途，不包含路径或凭据。 */
  public record View(String key, String label, int maxBytes, long version, boolean configured) {}

  /**
   * @return 品牌图片的当前版本和状态
   */
  public List<View> display() {
    var states =
        store.states().stream()
            .collect(Collectors.toMap(BrandStore.State::slot, Function.identity()));
    return Arrays.stream(BrandSlot.values())
        .map(
            slot -> {
              var state = states.get(slot.key());
              return view(
                  slot,
                  state == null ? 0 : state.version(),
                  state != null && state.mediaType() != null);
            })
        .toList();
  }

  /**
   * @param slot 已登记用途
   * @param version 客户端读取的原版本
   * @param image 已经验证重编码的图片，空表示恢复默认
   * @param reason 变更原因
   * @return 保存后的版本
   */
  @Transactional(rollbackFor = Exception.class)
  public View save(BrandSlot slot, long version, BrandStore.Image image, String reason) {
    actions.requireCurrent(SETTINGS_WRITE);
    if (reason == null || reason.strip().length() < 2 || reason.strip().length() > 200)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "请填写2—200字变更原因");
    if (!store.save(slot.key(), version, image))
      throw new BusinessException(CommonCode.ETAG_MISMATCH, "品牌图片已更新，请重新读取配置");
    audit.record(
        AuditEvent.success(
            "systemmanagement",
            image == null ? "RESET_BRAND_IMAGE" : "REPLACE_BRAND_IMAGE",
            "SETTING",
            slot.key(),
            Map.of("reason", reason.strip(), "version", version + 1)));
    return view(slot, version + 1, image != null);
  }

  /**
   * @param slot 固定用途键
   * @param version 地址请求的版本
   * @return 当前发布图片
   */
  public BrandStore.Image image(String slot, long version) {
    var img = store.image(BrandSlot.find(slot).key(), version);
    if (img == null) throw new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "品牌图片不存在");
    return img;
  }

  private static View view(BrandSlot slot, long version, boolean configured) {
    return new View(slot.key(), slot.label(), slot.maxBytes(), version, configured);
  }
}
