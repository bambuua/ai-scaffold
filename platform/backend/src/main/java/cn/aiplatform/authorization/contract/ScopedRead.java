package cn.aiplatform.authorization.contract;

import cn.aiplatform.shared.security.ActorIdentity.Subject;
import java.util.List;

/** 只读范围契约，HTTP入口只接受实际匹配的MVC路径。 */
public interface ScopedRead {
  /** 请求内可信判定，调用者不得从请求体构建。 */
  record Grant(String userId, String method, String path) {
    public static final String ATTRIBUTE = Grant.class.getName();
  }

  /** 单条已授权的范围条件，由资源存储适配翻译为参数化查询。 */
  record Rule(String kind, String anchor, boolean descendants) {
    /** 显式开放，仅跳过当前资源的数据谓词。 */
    public static final Rule OPEN = new Rule("OPEN", "", false);
  }

  /**
   * 识别已接入范围的请求并检查同角色匹配。
   *
   * @param subject 可信主体
   * @param method 已匹配的方法
   * @param path MVC模板
   * @return 有匹配规则时返回请求上下文，否则为空
   */
  Grant match(Subject subject, String method, String path);

  /**
   * 查询当前可信请求的指定资源规则。
   *
   * @param type 资源类型
   * @return null表示请求未进入范围模式，空集合表示拒绝所有数据
   */
  List<Rule> current(String type);
}
