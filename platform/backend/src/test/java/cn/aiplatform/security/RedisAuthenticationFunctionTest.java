package cn.aiplatform.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;
import org.springframework.test.context.TestPropertySource;

/** 与DB共用真实认证功能用例，Redis使用专库与专命名空间。 */
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:mysql://127.0.0.1:43316/f03_redis_function_test?connectionTimeZone=UTC",
      "platform.security.session.store=REDIS",
      "platform.security.session.redis.port=46379",
      "platform.security.session.redis-namespace=f03:function:redis"
    })
class RedisAuthenticationFunctionTest extends AuthenticationFunctionTest {
  @Autowired RedisIndexedSessionRepository redisSessions;
  @Autowired org.springframework.data.redis.connection.RedisConnectionFactory redisConnection;

  @Test
  void separateNamespaceCannotReadOrDeleteOtherEnvironmentSessions() {
    var template = new org.springframework.data.redis.core.RedisTemplate<String, Object>();
    template.setConnectionFactory(redisConnection);
    template.setKeySerializer(
        new org.springframework.data.redis.serializer.StringRedisSerializer());
    template.setHashKeySerializer(
        new org.springframework.data.redis.serializer.StringRedisSerializer());
    template.afterPropertiesSet();
    var other = new RedisIndexedSessionRepository(template);
    other.setRedisKeyNamespace("f03:function:other-namespace");
    var session = other.createSession();
    session.setAttribute("marker", "独立命名空间");
    other.save(session);
    try {
      assertThat(redisSessions.findById(session.getId())).isNull();
      redisSessions.deleteById(session.getId());
      assertThat(other.findById(session.getId()).getAttribute("marker").toString())
          .isEqualTo("独立命名空间");
    } finally {
      other.deleteById(session.getId());
    }
  }

  @Override
  @Test
  void databaseSessionLoginAndPublicStateWork() throws Exception {
    var client = new Client();
    var login = client.login("BOOTSTRAP", "f03admin", "F03.integration.password!");
    assertThat(login.getResponse().getStatus())
        .as(login.getResponse().getContentAsString())
        .isEqualTo(200);
    assertThat(client.getPath("/api/v1/session").getResponse().getStatus()).isEqualTo(200);
    String raw =
        new String(
            java.util.Base64.getDecoder().decode(client.cookie.getValue()),
            java.nio.charset.StandardCharsets.UTF_8);
    assertThat(redisSessions.findById(raw)).isNotNull();
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION", Long.class)).isZero();
  }
}
