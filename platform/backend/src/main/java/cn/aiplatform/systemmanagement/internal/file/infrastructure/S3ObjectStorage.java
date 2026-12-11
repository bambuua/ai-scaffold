package cn.aiplatform.systemmanagement.internal.file.infrastructure;

import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.systemmanagement.internal.file.application.ObjectStorage;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/** 通过 AWS SDK 使用私有桶；由部署提供区域、凭据链和可选兼容端点。 */
@Component
@ConditionalOnProperty(prefix = "platform.files", name = "driver", havingValue = "s3")
public class S3ObjectStorage implements ObjectStorage {
  private static final Logger LOG = LoggerFactory.getLogger(S3ObjectStorage.class);

  /** 私有对象桶。 */
  private final String bucket;

  /** 默认凭据链认证的同步客户端。 */
  private final S3Client client;

  /** 完整验证后才写远端对象。 */
  private final UploadContent validator = new UploadContent();

  /** 上传校验文件的私有暂存目录。 */
  private final Path staging;

  /**
   * @param bucket 私有桶
   * @param region 签名区域
   * @param endpoint 可选 S3 兼容服务端点
   * @param pathStyle 是否使用路径式寻址
   * @param staging 暂存目录
   */
  public S3ObjectStorage(
      @Value("${platform.files.s3.bucket}") String bucket,
      @Value("${platform.files.s3.region}") String region,
      @Value("${platform.files.s3.endpoint:}") String endpoint,
      @Value("${platform.files.s3.path-style:false}") boolean pathStyle,
      @Value("${platform.files.local-directory:./var/private-files}") String staging) {
    if (bucket.isBlank() || region.isBlank()) throw new IllegalArgumentException("S3 桶和区域不能为空");
    this.bucket = bucket;
    this.staging = Path.of(staging).toAbsolutePath().normalize();
    var builder =
        S3Client.builder()
            .region(Region.of(region))
            .forcePathStyle(pathStyle)
            .overrideConfiguration(
                config ->
                    config
                        .apiCallTimeout(Duration.ofMinutes(2))
                        .apiCallAttemptTimeout(Duration.ofSeconds(45)));
    if (!endpoint.isBlank()) builder.endpointOverride(URI.create(endpoint));
    this.client = builder.build();
  }

  @Override
  public String driver() {
    return "S3";
  }

  @Override
  public Verified put(String key, String name, long bytes, InputStream input) {
    Path temporary = staging.resolve(key + ".part");
    try {
      Files.createDirectories(staging);
      var verified = validator.stage(temporary, name, bytes, input);
      client.putObject(
          request -> request.bucket(bucket).key(key).contentType(verified.mediaType()),
          RequestBody.fromFile(temporary));
      return verified;
    } catch (IOException | SdkException failure) {
      LOG.warn("上传对象失败，文件标识={}，异常类别={}", key, failure.getClass().getSimpleName());
      throw unavailable();
    } finally {
      try {
        Files.deleteIfExists(temporary);
      } catch (IOException failure) {
        LOG.warn("文件暂存清理失败，文件标识={}", key);
      }
    }
  }

  @Override
  public InputStream open(String key) {
    try {
      return client.getObject(request -> request.bucket(bucket).key(key));
    } catch (SdkException failure) {
      LOG.warn("读取对象失败，文件标识={}，异常类别={}", key, failure.getClass().getSimpleName());
      throw unavailable();
    }
  }

  @Override
  public void delete(String key) {
    try {
      client.deleteObject(request -> request.bucket(bucket).key(key));
      Files.deleteIfExists(staging.resolve(key + ".part"));
    } catch (IOException | SdkException failure) {
      LOG.warn("删除对象失败，文件标识={}，异常类别={}", key, failure.getClass().getSimpleName());
      throw unavailable();
    }
  }

  /** 释放 SDK 连接池。 */
  @PreDestroy
  public void close() {
    client.close();
  }

  private static BusinessException unavailable() {
    return new BusinessException(CommonCode.DEPENDENCY_UNAVAILABLE, "文件存储暂不可用");
  }
}
