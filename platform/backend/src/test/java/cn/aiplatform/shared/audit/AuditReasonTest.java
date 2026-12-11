package cn.aiplatform.shared.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.ObjectMapper;

/** 校验公共审计对新旧原因的一致处理。 */
class AuditReasonTest {
  private final AuditMapper mapper = mock(AuditMapper.class);
  private final AuditTrail audit =
      new AuditTrail(
          mapper, new ObjectMapper(), Clock.systemUTC(), mock(ApplicationEventPublisher.class));

  @Test
  void preservesBusinessReasonAndOmitsUnapprovedFields() {
    assertEquals(
        Map.of("reason", "服务恢复，重新排队"),
        audit.safeSummary("{\"reason\":\"服务恢复，重新排队\",\"nested\":{\"detail\":\"不展示\"}}"));
    assertEquals(
        AuditTrail.RESTRICTED_REASON,
        audit.safeSummary("{\"reason\":\"JWT eyJzdWIiOiIxIn0.e30.signature\"}").get("reason"));
  }

  @Test
  void requiresReasonAndMasksCredentialBeforeInsert() {
    assertThrows(
        IllegalArgumentException.class,
        () ->
            audit.record(
                AuditEvent.success(
                    "systemmanagement", "RETRY_FILE_CLEANUP", "FILE", "file", Map.of())));
    audit.record(
        AuditEvent.success(
            "systemmanagement", "RETRY_FILE_CLEANUP", "FILE", "file", Map.of("reason", "密码：示例凭据")));
    var entry = ArgumentCaptor.forClass(AuditLogEntry.class);
    verify(mapper).insert(entry.capture());
    assertFalse(entry.getValue().detail().contains("示例凭据"));
    assertEquals(
        AuditTrail.RESTRICTED_REASON, audit.safeSummary(entry.getValue().detail()).get("reason"));
  }
}
