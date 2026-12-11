package cn.aiplatform.systemmanagement.internal.file.infrastructure;

import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.systemmanagement.internal.file.application.ObjectStorage.Verified;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.tika.Tika;

/** 本地与 S3 共用的流式暂存和内容检测。 */
final class UploadContent {
  private static final String XLSX =
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
  private static final Map<String, String> TYPES =
      Map.of(
          "png",
          "image/png",
          "jpg",
          "image/jpeg",
          "jpeg",
          "image/jpeg",
          "gif",
          "image/gif",
          "pdf",
          "application/pdf",
          "txt",
          "text/plain",
          "csv",
          "text/plain",
          "xlsx",
          XLSX);

  private final Tika detector = new Tika();

  Verified stage(Path staging, String name, long bytes, InputStream input) throws IOException {
    String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(java.util.Locale.ROOT);
    String expected = TYPES.get(extension);
    if (expected == null) invalidType();
    try {
      var digest = MessageDigest.getInstance("SHA-256");
      var hashing = new DigestInputStream(input, digest);
      try (var output = Files.newOutputStream(staging)) {
        byte[] buffer = new byte[8192];
        long remaining = bytes;
        while (remaining > 0) {
          int read = hashing.read(buffer, 0, (int) Math.min(buffer.length, remaining));
          if (read == -1) break;
          output.write(buffer, 0, read);
          remaining -= read;
        }
        if (remaining != 0 || hashing.read() != -1)
          throw new BusinessException(CommonCode.VALIDATION_ERROR, "文件长度与请求不一致");
      }
      String actual = detect(staging, expected);
      if (!expected.equals(actual)) invalidType();
      return new Verified(actual, HexFormat.of().formatHex(digest.digest()));
    } catch (NoSuchAlgorithmException impossible) {
      throw new IllegalStateException("运行环境缺少 SHA-256", impossible);
    }
  }

  private String detect(Path file, String expected) throws IOException {
    String actual;
    try (var input = Files.newInputStream(file)) {
      actual = detector.detect(input);
    }
    if (!XLSX.equals(expected)) return actual;
    if (!"application/zip".equals(actual) && !XLSX.equals(actual)) return actual;
    // 用 POI 检查 OOXML 内容类型和宏部件，不将任意 ZIP 当作表格。
    try (var workbook = OPCPackage.open(file.toFile(), PackageAccess.READ)) {
      boolean sheet =
          !workbook
              .getPartsByContentType(
                  "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml")
              .isEmpty();
      boolean macro =
          workbook.getParts().stream()
              .anyMatch(
                  part ->
                      part.getPartName()
                              .getName()
                              .toLowerCase(java.util.Locale.ROOT)
                              .contains("vbaproject")
                          || part.getContentType()
                              .toLowerCase(java.util.Locale.ROOT)
                              .contains("macroenabled"));
      return sheet && !macro ? XLSX : "application/zip";
    } catch (org.apache.poi.openxml4j.exceptions.InvalidFormatException invalid) {
      return "application/zip";
    }
  }

  private static void invalidType() {
    throw new BusinessException(CommonCode.UNSUPPORTED_MEDIA_TYPE, "文件类型不受支持或文件内容与扩展名不一致");
  }
}
