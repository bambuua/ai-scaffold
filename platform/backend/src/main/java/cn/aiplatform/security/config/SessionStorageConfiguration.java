package cn.aiplatform.security.config;

import cn.aiplatform.security.internal.application.SecuritySettings;
import cn.aiplatform.security.internal.infrastructure.web.SessionStorageFailureFilter;
import java.time.Duration;
import java.util.Set;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.session.config.SessionRepositoryCustomizer;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;
import org.springframework.session.data.redis.config.annotation.web.http.EnableRedisIndexedHttpSession;
import org.springframework.session.jdbc.config.annotation.web.http.EnableJdbcHttpSession;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.DefaultCookieSerializer;
import org.springframework.session.web.http.SessionRepositoryFilter;

/** 互斥选择官方会话仓库，禁止依赖类路径顺序或故障自动回退。 */
@Configuration
@EnableConfigurationProperties(SecuritySettings.class)
public class SessionStorageConfiguration {
  @Bean
  FilterRegistrationBean<SessionStorageFailureFilter> sessionStorageFailureRegistration(
      tools.jackson.databind.ObjectMapper json) {
    var registration = new FilterRegistrationBean<>(new SessionStorageFailureFilter(json));
    registration.setOrder(SessionRepositoryFilter.DEFAULT_ORDER - 1);
    return registration;
  }

  @Bean
  FilterRegistrationBean<SessionRepositoryFilter<?>> sessionFilterRegistration(
      SessionRepositoryFilter<?> filter) {
    var registration = new FilterRegistrationBean<SessionRepositoryFilter<?>>(filter);
    registration.setOrder(SessionRepositoryFilter.DEFAULT_ORDER);
    registration.setDispatcherTypes(
        jakarta.servlet.DispatcherType.REQUEST,
        jakarta.servlet.DispatcherType.ASYNC,
        jakarta.servlet.DispatcherType.ERROR);
    return registration;
  }

  @Bean
  CookieSerializer cookieSerializer(SecuritySettings settings) {
    var uri = java.net.URI.create(settings.getPublicBaseUrl());
    boolean https = "https".equals(uri.getScheme());
    if (!https
        && !("http".equals(uri.getScheme())
            && Set.of("127.0.0.1", "localhost", "::1", "[::1]").contains(uri.getHost())))
      throw new IllegalStateException("外部地址须为HTTPS，本地回环验证例外");
    var serializer = new DefaultCookieSerializer();
    serializer.setCookieName(settings.getSession().getCookieName());
    serializer.setUseHttpOnlyCookie(true);
    serializer.setUseSecureCookie(https);
    serializer.setSameSite("Lax");
    serializer.setCookiePath("/");
    return serializer;
  }

  @Configuration
  @ConditionalOnProperty(
      prefix = "platform.security.session",
      name = "store",
      havingValue = "DB",
      matchIfMissing = true)
  @EnableJdbcHttpSession(maxInactiveIntervalInSeconds = 1800)
  static class DatabaseSessions {}

  @Configuration
  @ConditionalOnProperty(
      prefix = "platform.security.session",
      name = "store",
      havingValue = "REDIS")
  @EnableRedisIndexedHttpSession(maxInactiveIntervalInSeconds = 1800)
  static class RedisSessions {
    @Bean
    LettuceConnectionFactory redisConnectionFactory(SecuritySettings settings) {
      var value = settings.getSession().getRedis();
      var redis = new RedisStandaloneConfiguration(value.getHost(), value.getPort());
      redis.setDatabase(value.getDatabase());
      if (value.getUsername() != null && !value.getUsername().isBlank())
        redis.setUsername(value.getUsername());
      if (value.getPassword() != null && !value.getPassword().isBlank())
        redis.setPassword(RedisPassword.of(value.getPassword()));
      var client = LettuceClientConfiguration.builder().commandTimeout(Duration.ofSeconds(2));
      client.clientOptions(
          io.lettuce.core.ClientOptions.builder()
              .socketOptions(
                  io.lettuce.core.SocketOptions.builder()
                      .connectTimeout(Duration.ofSeconds(2))
                      .build())
              .build());
      if (value.isSsl()) client.useSsl();
      return new LettuceConnectionFactory(redis, client.build());
    }

    @Bean
    SmartInitializingSingleton verifyRedisConnection(LettuceConnectionFactory connection) {
      return () -> {
        try (var redis = connection.getConnection()) {
          if (!"PONG".equals(redis.ping())) throw new IllegalStateException("Redis会话连接验证未通过");
        }
      };
    }

    @Bean
    SessionRepositoryCustomizer<RedisIndexedSessionRepository> redisSessionNamespace(
        SecuritySettings settings) {
      return repository ->
          repository.setRedisKeyNamespace(settings.getSession().getRedisNamespace());
    }
  }
}
