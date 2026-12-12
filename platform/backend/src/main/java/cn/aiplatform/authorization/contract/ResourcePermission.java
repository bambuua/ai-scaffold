package cn.aiplatform.authorization.contract;

import java.util.Set;

/** 实例判定仅提供正向证据。业务仍需校验实际操作入口、版本和状态。 */
public interface ResourcePermission {
  /**
   * @param type 业务端声明的类型
   * @param id 真实对象主键
   * @param action 业务端固定动作
   * @param method 受信的接口方法，不能来自客户端字段
   * @param path 受信的接口模板
   * @return 命中的主体类别，无资格或无授权时为空
   */
  Set<String> sources(String type, String id, String action, String method, String path);
}
