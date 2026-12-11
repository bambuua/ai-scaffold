package cn.aiplatform.security.internal.auditing.application;

import java.util.List;

/** 认证主体与当前登录账号的最小查询契约。 */
public interface AuditActorDirectory {
  /** 账号可能无法关联，调用者保留原审计主体。 */
  record Account(String id, String username) {}

  /**
   * @param ids 当前页面的非空认证主体 ID 批次
   * @return 可关联的账号信息
   */
  List<Account> accounts(List<String> ids);

  /**
   * @param username 登录账号
   * @return 同名的认证主体 ID
   */
  List<String> ids(String username);
}
