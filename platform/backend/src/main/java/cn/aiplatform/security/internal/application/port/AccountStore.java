package cn.aiplatform.security.internal.application.port;

import cn.aiplatform.security.internal.domain.AuthAccount;
import cn.aiplatform.security.internal.domain.PasswordState;
import cn.aiplatform.security.internal.domain.SubjectKind;

/** 认证元数据存取端口，不让用例依赖SQL。 */
public interface AccountStore {
  /**
   * 查找认证主体。
   *
   * @param id 认证ID
   * @return 快照或空
   */
  AuthAccount find(String id);

  /**
   * 查找某业务身份的认证元数据。
   *
   * @param kind 身份域
   * @param subjectId 业务ID或引导用户名
   * @return 快照或空
   */
  AuthAccount bySubject(SubjectKind kind, String subjectId);

  /**
   * 幂等建立元数据，不覆盖密码。
   *
   * @param kind 身份域
   * @param subjectId 业务ID
   * @param state 初始凭据状态
   * @return 权威快照
   */
  AuthAccount ensure(SubjectKind kind, String subjectId, PasswordState state);

  /**
   * 在业务事务内锁定认证行。
   *
   * @param id 认证ID
   * @return 锁后快照
   */
  AuthAccount lock(String id);

  /**
   * 乐观锁保存完整快照。
   *
   * @param account 新版本
   * @param expected 旧版本
   */
  void save(AuthAccount account, long expected);
}
