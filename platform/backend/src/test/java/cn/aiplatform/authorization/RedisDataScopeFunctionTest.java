package cn.aiplatform.authorization;

import org.springframework.test.context.TestPropertySource;

/** 使用隔离库和Redis会话验证同一业务授权行为。 */
@org.springframework.context.annotation.Import(DataScopeFunctionTest.ObjectFixture.class)
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:mysql://127.0.0.1:43316/f05_scope_redis_function_test?connectionTimeZone=UTC",
      "platform.security.session.store=REDIS",
      "platform.security.session.redis.port=46379",
      "platform.security.session.redis-namespace=f05:scope:function"
    })
class RedisDataScopeFunctionTest extends DataScopeFunctionTest {}
