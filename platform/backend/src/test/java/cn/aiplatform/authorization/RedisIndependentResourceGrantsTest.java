package cn.aiplatform.authorization;

import org.springframework.test.context.TestPropertySource;

/** Redis会话选项下复用独立授权规则，数据库和命名空间均隔离。 */
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:mysql://127.0.0.1:43316/f04_v3_redis_function_test?connectionTimeZone=UTC",
      "platform.security.session.store=REDIS",
      "platform.security.session.redis.port=46379",
      "platform.security.session.redis-namespace=f04:v3:independent"
    })
class RedisIndependentResourceGrantsTest extends IndependentResourceGrantsTest {}
