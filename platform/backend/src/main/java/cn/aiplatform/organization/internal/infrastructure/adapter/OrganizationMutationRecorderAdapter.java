package cn.aiplatform.organization.internal.infrastructure.adapter;

import cn.aiplatform.organization.internal.application.port.OrganizationMutationRecorder;
import cn.aiplatform.organization.internal.application.port.OrganizationStructureLock;
import cn.aiplatform.organization.internal.domain.model.OrganizationAction;
import cn.aiplatform.organization.internal.infrastructure.persistence.mapper.OrganizationTechnicalMapper;
import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** 组织变更的事务性副作用协调；审计统一委托公共能力。 */
@Component
public class OrganizationMutationRecorderAdapter implements OrganizationMutationRecorder {
  /** 组织事件及结构元数据映射，不承担公共审计存储。 */
  private final OrganizationTechnicalMapper mapper;

  /** 组织事件JSON序列化能力，审计序列化由公共组件负责。 */
  private final ObjectMapper json;

  /** 组织修订号能力，须参与当前业务事务。 */
  private final OrganizationStructureLock structureLock;

  /** 公共审计能力；成功记录必须加入当前业务事务。 */
  private final AuditTrail audit;

  public OrganizationMutationRecorderAdapter(
      OrganizationTechnicalMapper mapper,
      ObjectMapper json,
      OrganizationStructureLock structureLock,
      AuditTrail audit) {
    this.mapper = mapper;
    this.json = json;
    this.structureLock = structureLock;
    this.audit = audit;
  }

  /**
   * 同事务追加脱敏审计、可靠事件及修订号，并发布提交后日志事件。
   *
   * @param kind 机构或部门固定类型标识。
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   * @param version 对象版本，写指令为预期值、事件记录为成功后的新值。
   * @param action 本次组织变更动作，使用固定枚举值。
   * @param before 变更前快照，新建时为空，不修改历史事实。
   * @param after 变更后快照，删除时为空；公共审计统一执行脱敏。
   * @param reason 可空操作原因，最多500字；仅写受控审计。
   */
  public void changed(
      String kind,
      String id,
      long version,
      OrganizationAction action,
      Object before,
      Object after,
      String reason) {
    String eventId = UUID.randomUUID().toString();
    var snapshots = new LinkedHashMap<String, Object>();
    snapshots.put("before", before);
    snapshots.put("after", after);
    snapshots.put("reason", reason);
    audit.record(AuditEvent.success("organization", action.name(), kind, id, snapshots));
    var event = new LinkedHashMap<String, Object>();
    event.put("eventId", eventId);
    event.put("objectId", id);
    event.put("operation", action);
    event.put("version", version);
    event.put("occurredAt", Instant.now().toString());
    event.put("traceId", MDC.get("traceId"));
    mapper.event(eventId, kind, id, version, encode(event));
    structureLock.bumpRevision();
  }

  private String encode(Object value) {
    try {
      return json.writeValueAsString(value);
    } catch (JacksonException e) {
      throw new IllegalStateException("审计序列化失败", e);
    }
  }
}
