package cn.aiplatform.organization.internal.infrastructure.adapter;

import cn.aiplatform.organization.internal.application.port.ImportJobStore;
import cn.aiplatform.organization.internal.domain.model.OrganizationError;
import cn.aiplatform.organization.internal.domain.model.TransferAction;
import cn.aiplatform.organization.internal.infrastructure.persistence.mapper.ImportJobMapper;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 导入任务仓储实现，重复提交不重复写业务节点。 */
@Component
public class ImportJobAdapter implements ImportJobStore {
  /** 导入任务持久化映射，提交状态参与业务事务。 */
  private final ImportJobMapper mapper;

  /** 统一审计能力，任务仅提供行数、状态和文件摘要。 */
  private final AuditTrail audit;

  public ImportJobAdapter(ImportJobMapper mapper, AuditTrail audit) {
    this.audit = audit;
    this.mapper = mapper;
  }

  /**
   * 持久化预检任务快照，不写入机构和部门业务表。
   *
   * @param job 含归属、修订号和有效期的导入快照。
   */
  @Transactional(rollbackFor = Exception.class)
  public void save(Job job) {
    mapper.save(job);
    record(job, TransferAction.IMPORT_PREVIEWED);
  }

  /**
   * 按标识读取权威记录，不存在返回空，由调用用例决定业务错误。
   *
   * @return 权威持久化快照，不存在返回空。
   * @param id 服务端分配的导入任务ID，应用用例检查任务归属。
   */
  public Job find(String id) {
    return mapper.find(id);
  }

  /**
   * 以条件更新将READY任务标记完成，重复提交不得重复写业务。
   *
   * @param id 服务端分配的导入任务ID，应用用例检查任务归属。
   */
  @Transactional(rollbackFor = Exception.class)
  public void committed(String id) {
    if (mapper.committed(id) != 1)
      throw new BusinessException(OrganizationError.IMPORT_INVALID, "导入任务状态已变化");
    record(mapper.find(id), TransferAction.IMPORT_COMMITTED);
  }

  /**
   * 批量读取已用编码和墓碑，避免预检逐行查询。
   *
   * @return 包含墓碑的已使用编码集合。
   */
  public Set<String> usedCodes() {
    return mapper.usedCodes();
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public int purge(Instant expiredBefore, Instant committedBefore, int batchSize) {
    return mapper.purge(expiredBefore, committedBefore, batchSize);
  }

  /** 任务和摘要审计共享事务，提交后再输出最小运行日志。 */
  private void record(Job job, TransferAction action) {
    var detail = new LinkedHashMap<String, Object>();
    detail.put("rowCount", job.rowCount());
    detail.put("status", job.status());
    detail.put("fileSha256", job.fileSha256());
    audit.record(AuditEvent.success("organization", action.name(), "IMPORT", job.id(), detail));
  }
}
