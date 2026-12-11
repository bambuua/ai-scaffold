package cn.aiplatform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(
    excludeName = {
      "org.springframework.boot.session.autoconfigure.SessionAutoConfiguration",
      "org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration",
      "org.springframework.boot.data.redis.autoconfigure.DataRedisReactiveAutoConfiguration",
      "org.springframework.boot.data.redis.autoconfigure.DataRedisRepositoriesAutoConfiguration"
    })
public class PlatformApplication {
  /**
   * 启动平台并由Spring完成配置、迁移和组件装配。
   *
   * @param args 应用启动参数，不输出其中的凭据。
   */
  public static void main(String[] args) {
    SpringApplication.run(PlatformApplication.class, args);
  }
}
