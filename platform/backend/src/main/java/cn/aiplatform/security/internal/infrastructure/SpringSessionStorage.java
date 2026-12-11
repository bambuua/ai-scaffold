package cn.aiplatform.security.internal.infrastructure;

import cn.aiplatform.security.internal.application.port.SessionStorage;
import cn.aiplatform.security.internal.domain.AuthError;
import cn.aiplatform.shared.error.BusinessException;
import org.springframework.dao.DataAccessException;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Component;

/** 仅委托官方会话仓库，不自写数据库或Redis会话协议。 */
@Component
public class SpringSessionStorage implements SessionStorage {
  /** 当前选定的唯一框架仓库。 */
  private final FindByIndexNameSessionRepository<? extends Session> repository;

  public SpringSessionStorage(FindByIndexNameSessionRepository<? extends Session> repository) {
    this.repository = repository;
  }

  @Override
  public void delete(String repositoryId) {
    repository.deleteById(repositoryId);
  }

  @Override
  public boolean exists(String repositoryId) {
    try {
      var session = repository.findById(repositoryId);
      return session != null && !session.isExpired();
    } catch (DataAccessException ex) {
      throw new BusinessException(AuthError.AUTH_STORAGE_UNAVAILABLE, "会话存储暂不可用，请稍后重试");
    }
  }
}
