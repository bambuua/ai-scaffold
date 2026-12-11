package cn.aiplatform.organization.internal.infrastructure.config;

import cn.aiplatform.organization.internal.application.model.ImportRetentionPolicy;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 仅负责绑定导入清理配置，业务用例依赖纯策略对象。 */
@Configuration
@EnableScheduling
@EnableConfigurationProperties(ImportMaintenanceConfiguration.Properties.class)
public class ImportMaintenanceConfiguration {
  /** 启动时校验配置，禁止零/负保留时间或无界清理。 */
  @ConfigurationProperties("platform.organization.imports")
  public record Properties(
      /** 未提交任务到期后的额外保留时长。 */
      @DefaultValue("24h") Duration expiredRetention,
      /** 已提交任务摘要保留时长。 */
      @DefaultValue("7d") Duration committedRetention,
      /** 单次最大清理条数。 */
      @DefaultValue("100") int cleanupBatchSize) {
    public Properties {
      if (expiredRetention == null
          || expiredRetention.isNegative()
          || expiredRetention.isZero()
          || committedRetention == null
          || committedRetention.isNegative()
          || committedRetention.isZero()
          || cleanupBatchSize < 1
          || cleanupBatchSize > 1000)
        throw new IllegalArgumentException("导入保留时间必须为正数，清理批次须为1至1000");
    }
  }

  /**
   * 将外部配置转换为应用策略，防止应用层依赖配置适配器。
   *
   * @param properties 已通过启动校验的配置
   * @return 导入任务清理策略
   */
  @Bean
  public ImportRetentionPolicy importRetentionPolicy(Properties properties) {
    return new ImportRetentionPolicy(
        properties.expiredRetention(),
        properties.committedRetention(),
        properties.cleanupBatchSize());
  }
}
