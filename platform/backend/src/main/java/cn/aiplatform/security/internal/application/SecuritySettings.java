package cn.aiplatform.security.internal.application;

import cn.aiplatform.security.internal.domain.SessionStoreType;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 类型化部署参数，不生成包含密码/客户端秘密的toString。 */
@Getter
@Setter
@ConfigurationProperties(prefix = "platform.security")
public class SecuritySettings {
  /** 固定外部地址，生成链接和OIDC回调时不信任请求Host。 */
  private String publicBaseUrl = "http://127.0.0.1:8080";

  /** 二选一会话设置。 */
  private Session session = new Session();

  /** 可选单一企业OIDC。 */
  private Oidc oidc = new Oidc();

  @Getter
  @Setter
  public static class Session {
    /** 默认为数据库。 */
    private SessionStoreType store = SessionStoreType.DB;

    /** 切换仓库时显式更新Cookie名并注销旧目录。 */
    private String cookieName = "SESSION";

    /** Redis专用部署命名空间。 */
    private String redisNamespace = "ai-platform:local:session";

    /** Redis连接参数；DB模式不创建连接。 */
    private Redis redis = new Redis();
  }

  @Getter
  @Setter
  public static class Redis {
    /** 主节点地址。 */
    private String host = "127.0.0.1";

    /** 主节点端口。 */
    private int port = 6379;

    /** 独立实例数据库编号。 */
    private int database = 0;

    /** ACL用户名。 */
    private String username;

    /** 只从秘密配置读取。 */
    private String password;

    /** 企业连接是否要求TLS。 */
    private boolean ssl;
  }

  @Getter
  @Setter
  public static class Oidc {
    /** 默认关闭，不装配发现与协议端点。 */
    private boolean enabled;

    /** 可信发行者。 */
    private String issuer;

    /** 客户端ID。 */
    private String clientId;

    /** 客户端秘密引用解析值。 */
    private String clientSecret;

    /** 企业入口显示名。 */
    private String displayName = "企业登录";
  }
}
