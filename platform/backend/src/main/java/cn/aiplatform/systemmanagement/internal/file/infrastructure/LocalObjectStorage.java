package cn.aiplatform.systemmanagement.internal.file.infrastructure;

import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.systemmanagement.internal.file.application.ObjectStorage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** 以独立私有目录存放完整对象，校验通过后原子发布。 */
@Component
@ConditionalOnProperty(
    prefix = "platform.files",
    name = "driver",
    havingValue = "local",
    matchIfMissing = true)
public class LocalObjectStorage implements ObjectStorage {
  private static final Logger LOG = LoggerFactory.getLogger(LocalObjectStorage.class);

  /** 显式部署的私有根目录。 */
  private final Path root;

  /** 驱动共用的文件校验。 */
  private final UploadContent validator = new UploadContent();

  /**
   * @param location 私有存储目录
   */
  public LocalObjectStorage(
      @Value("${platform.files.local-directory:./var/private-files}") String location) {
    root = Path.of(location).toAbsolutePath().normalize();
  }

  @Override
  public String driver() {
    return "LOCAL";
  }

  @Override
  public Verified put(String key, String name, long bytes, InputStream input) {
    Path staging = root.resolve(key + ".part");
    try {
      Files.createDirectories(root);
      var verified = validator.stage(staging, name, bytes, input);
      Files.move(staging, root.resolve(key), StandardCopyOption.ATOMIC_MOVE);
      return verified;
    } catch (IOException failure) {
      LOG.warn("本地文件上传失败，文件标识={}", key, failure);
      throw unavailable();
    } finally {
      try {
        Files.deleteIfExists(staging);
      } catch (IOException failure) {
        LOG.warn("文件暂存清理失败，文件标识={}", key, failure);
      }
    }
  }

  @Override
  public InputStream open(String key) {
    try {
      return Files.newInputStream(root.resolve(key));
    } catch (IOException failure) {
      LOG.warn("读取文件失败，文件标识={}", key, failure);
      throw unavailable();
    }
  }

  @Override
  public void delete(String key) {
    try {
      Files.deleteIfExists(root.resolve(key));
      Files.deleteIfExists(root.resolve(key + ".part"));
    } catch (IOException failure) {
      LOG.warn("清理文件失败，文件标识={}", key, failure);
      throw unavailable();
    }
  }

  private static BusinessException unavailable() {
    return new BusinessException(CommonCode.DEPENDENCY_UNAVAILABLE, "文件存储暂不可用");
  }
}
