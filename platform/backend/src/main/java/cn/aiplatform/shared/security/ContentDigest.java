package cn.aiplatform.shared.security;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** 基于JDK计算内容指纹，用于审计关联，不作为密码哈希或数字签名。 */
public final class ContentDigest {
  private ContentDigest() {}

  /**
   * 计算原始内容的SHA-256摘要，不保留内容。
   *
   * @param content 已受容量限制的原始字节，不可为空
   * @return 小写十六进制摘要，固定64字符
   */
  public static String sha256(byte[] content) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("JDK缺少标准SHA-256实现", e);
    }
  }
}
