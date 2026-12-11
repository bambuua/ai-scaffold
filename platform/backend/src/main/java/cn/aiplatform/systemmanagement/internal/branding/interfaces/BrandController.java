package cn.aiplatform.systemmanagement.internal.branding.interfaces;

import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.SETTINGS_WRITE;

import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ApiAccess;
import cn.aiplatform.systemmanagement.internal.branding.application.BrandImages;
import cn.aiplatform.systemmanagement.internal.branding.domain.BrandSlot;
import cn.aiplatform.systemmanagement.internal.branding.infrastructure.BrandImageEncoder;
import java.io.IOException;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 公共品牌展示与授权配置修改。 */
@RestController
public class BrandController {
  /** 品牌发布与版本控制。 */
  private final BrandImages images;

  /** 图片格式和像素校验。 */
  private final BrandImageEncoder encoder;

  /**
   * @param images 图片发布服务
   * @param encoder PNG 和 JPEG 校验与重编码
   */
  public BrandController(BrandImages images, BrandImageEncoder encoder) {
    this.images = images;
    this.encoder = encoder;
  }

  /**
   * @return 可匿名读取的品牌图片状态
   */
  @GetMapping("/api/v1/branding")
  @ApiAccess(kind = ApiAccess.Kind.PUBLIC, name = "查看公开品牌图片配置")
  public ResponseEntity<List<BrandImages.View>> display() {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(images.display());
  }

  /**
   * @param slot 固定用途键
   * @param version 当前版本
   * @return 仅匹配当前版本的图片
   */
  @GetMapping("/api/v1/branding/{slot}/image/{version}")
  @ApiAccess(kind = ApiAccess.Kind.PUBLIC, name = "查看当前品牌图片")
  public ResponseEntity<byte[]> image(@PathVariable String slot, @PathVariable long version) {
    var image = images.image(slot, version);
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noCache())
        .header("X-Content-Type-Options", "nosniff")
        .contentType(MediaType.parseMediaType(image.mediaType()))
        .body(image.bytes());
  }

  /**
   * @param slot 固定用途键
   * @param tag 读取的当前版本
   * @param file 待校验图片
   * @param reason 变更原因
   * @return 已发布的状态和版本
   * @throws IOException multipart 上传流不可读
   */
  @PutMapping("/api/v1/settings/branding/{slot}/image")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = SETTINGS_WRITE, name = "替换品牌图片")
  public BrandImages.View replace(
      @PathVariable String slot,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @RequestPart("file") MultipartFile file,
      @RequestParam String reason)
      throws IOException {
    var target = BrandSlot.find(slot);
    long version = version(tag);
    try (var input = file.getInputStream()) {
      return images.save(target, version, encoder.encode(target, file.getSize(), input), reason);
    }
  }

  /**
   * @param slot 固定用途键
   * @param tag 读取的当前版本
   * @param input 恢复原因
   * @return 恢复后状态
   */
  @PostMapping("/api/v1/settings/branding/{slot}/reset")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = SETTINGS_WRITE, name = "恢复默认品牌图片")
  public BrandImages.View reset(
      @PathVariable String slot,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @RequestBody Reset input) {
    return images.save(BrandSlot.find(slot), version(tag), null, input.reason());
  }

  /** 恢复默认图片的原因。 */
  public record Reset(String reason) {}

  private static long version(String tag) {
    if (tag == null) throw new BusinessException(CommonCode.ETAG_REQUIRED, "请刷新配置后再提交");
    if (!tag.matches("\"(?:0|[1-9][0-9]{0,17})\""))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "If-Match版本格式无效");
    return Long.parseLong(tag.substring(1, tag.length() - 1));
  }
}
