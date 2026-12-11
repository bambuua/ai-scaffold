package cn.aiplatform.authorization;

import org.springframework.test.context.TestPropertySource;

/** Redis会话与数据库会话使用相同组织授权事实。 */
@TestPropertySource(
    properties = {
      "spring.datasource.url=jdbc:mysql://127.0.0.1:43316/f06_org_redis_function_test?connectionTimeZone=UTC",
      "platform.security.session.store=REDIS",
      "platform.security.session.redis.port=46379",
      "platform.security.session.redis-namespace=f06:org:function"
    })
class RedisOrganizationGrantFunctionTest extends OrganizationGrantFunctionTest {}
