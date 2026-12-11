package cn.aiplatform.authorization;

import org.springframework.test.context.TestPropertySource;

/** 与DB完全复用授权/双设备撤权用例，Redis只替换Session仓库且使用独立命名空间。 */
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:mysql://127.0.0.1:43316/f04_rbac_redis_function_test?connectionTimeZone=UTC",
      "platform.security.session.store=REDIS",
      "platform.security.session.redis.port=46379",
      "platform.security.session.redis-namespace=f04:rbac:functional"
    })
class RedisRbacFunctionTest extends RbacFunctionTest {}
