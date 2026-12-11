package cn.aiplatform.systemmanagement.internal.branding.infrastructure;

import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.systemmanagement.internal.branding.application.BrandStore;
import cn.aiplatform.systemmanagement.internal.branding.domain.BrandSlot;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.stereotype.Component;

/** 只解码 PNG/JPEG，先检查像素边界，再重编码去除输入元数据。 */
@Component
public class BrandImageEncoder {
  /**
   * @param slot 用途和图片限制
   * @param size 请求部分的实际字节数
   * @param input 上传流，由控制器关闭
   * @return 可进入公开品牌目录的已验证图片
   */
  public BrandStore.Image encode(BrandSlot slot, long size, InputStream input) {
    if (size > slot.maxBytes()) throw tooLarge();
    if (size <= 0) throw badImage();
    try (var source = new MemoryCacheImageInputStream(input)) {
      var readers = ImageIO.getImageReaders(source);
      if (!readers.hasNext()) throw badImage();
      var reader = readers.next();
      try {
        String format = reader.getFormatName().toLowerCase(Locale.ROOT);
        if (!format.equals("png") && !format.equals("jpeg")) throw badImage();
        reader.setInput(source, true, true);
        int width = reader.getWidth(0);
        int height = reader.getHeight(0);
        if (width <= 0
            || height <= 0
            || width > slot.maxEdge()
            || height > slot.maxEdge()
            || (long) width * height > slot.maxPixels()) throw tooLarge();
        var raster = reader.read(0);
        if (raster == null) throw badImage();
        return reencode(raster, format, slot.maxBytes());
      } finally {
        reader.dispose();
      }
    } catch (IOException | IllegalArgumentException invalid) {
      throw badImage();
    }
  }

  private static BrandStore.Image reencode(BufferedImage image, String format, int limit)
      throws IOException {
    boolean png = format.equals("png");
    var normalized =
        new BufferedImage(
            image.getWidth(),
            image.getHeight(),
            png ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
    var graphics = normalized.createGraphics();
    try {
      graphics.drawImage(image, 0, 0, null);
    } finally {
      graphics.dispose();
    }
    var output = new ByteArrayOutputStream();
    if (!ImageIO.write(normalized, format, output)) throw badImage();
    if (output.size() > limit) throw tooLarge();
    return new BrandStore.Image(png ? "image/png" : "image/jpeg", output.toByteArray());
  }

  private static BusinessException badImage() {
    return new BusinessException(CommonCode.UNSUPPORTED_MEDIA_TYPE, "请选择可读取的 PNG 或 JPEG 图片");
  }

  private static BusinessException tooLarge() {
    return new BusinessException(CommonCode.FILE_TOO_LARGE, "图片大小或图像尺寸超过当前用途限制");
  }
}
