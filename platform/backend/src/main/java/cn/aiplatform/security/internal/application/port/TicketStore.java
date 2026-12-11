package cn.aiplatform.security.internal.application.port;

import cn.aiplatform.security.internal.domain.PasswordTicket;

/** 单次高熵票据摘要存储。 */
public interface TicketStore {
  /**
   * 查找摘要，最终消费仍要在事务内重读。
   *
   * @param hash SHA256摘要
   * @return 票据或空
   */
  PasswordTicket byHash(byte[] hash);

  /**
   * 在认证行之后锁定票据。
   *
   * @param id 票据ID
   * @return 当前票据
   */
  PasswordTicket lock(String id);

  /**
   * 保存新票据。
   *
   * @param ticket 新票据
   */
  void insert(PasswordTicket ticket);

  /**
   * 条件消费或撤销票据。
   *
   * @param ticket 新快照
   * @param expected 旧版本
   */
  void save(PasswordTicket ticket, long expected);

  /**
   * 撤销该主体未用票据。
   *
   * @param accountId 认证主体
   */
  void revokeUnused(String accountId);
}
