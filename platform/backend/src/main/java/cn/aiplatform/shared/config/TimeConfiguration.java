package cn.aiplatform.shared.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 提供可替换时钟，过期判断不依赖测试时真实等待。 */
@Configuration
public class TimeConfiguration {
  @Bean
  public Clock clock() {
    return Clock.systemUTC();
  }
}
