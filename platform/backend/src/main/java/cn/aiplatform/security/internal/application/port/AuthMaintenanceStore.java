package cn.aiplatform.security.internal.application.port;

import cn.aiplatform.security.internal.domain.ManagedSession;
import cn.aiplatform.security.internal.domain.RegistrationApplication;
import cn.aiplatform.security.internal.domain.SessionStoreType;
import java.time.LocalDateTime;
import java.util.List;

/** 认证短期数据维护；所有批次有限，不扫描Redis全量键空间。 */
public interface AuthMaintenanceStore {
  /**
   * 读取到期、已撤销或关联身份变化的目录批次。
   *
   * @param store 当前仓库类型
   * @param now 当前UTC时间
   * @return 最多500条候选
   */
  List<ManagedSession> sessionCandidates(SessionStoreType store, LocalDateTime now);

  /**
   * 读取超过180天仍待审核的申请。
   *
   * @param before 提交截止时间
   * @return 最多100条申请
   */
  List<RegistrationApplication> abandonedApplications(LocalDateTime before);

  /**
   * 删除超过保留期的票据及会话目录，保留审计。
   *
   * @param now 当前UTC时间
   * @return 本批删除总数
   */
  int purge(LocalDateTime now);

  /**
   * 仓库删除成功后标记重试进度，不记录真实会话ID。
   *
   * @param managementId 非凭据目录ID
   */
  void repositoryDeleted(String managementId);

  /**
   * 原子结束仍到期的活动目录，避免候选读取后刚续期的会话被误删。
   *
   * @param managementId 目录ID
   * @param now 本批次UTC时间
   * @return 是否已结束，可继续删除仓库记录
   */
  boolean expireIfDue(String managementId, LocalDateTime now);
}
