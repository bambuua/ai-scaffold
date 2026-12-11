package cn.aiplatform.systemmanagement;

import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.NOTICE_READ;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ActionGuard;
import cn.aiplatform.systemmanagement.internal.file.application.FileStore;
import cn.aiplatform.systemmanagement.internal.file.application.ObjectStorage;
import cn.aiplatform.systemmanagement.internal.file.application.PrivateFiles;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

/** 清理失败必须留下治理诊断，并允许同批其他对象继续处理。 */
class PrivateFileCleanupTest {
  @Test
  void rejectsReferencesBeforeReadingWhenNoticeAccessIsMissing() {
    var guard = mock(ActionGuard.class);
    var store = mock(FileStore.class);
    doThrow(new BusinessException(CommonCode.FORBIDDEN, "缺少通知权限"))
        .when(guard)
        .requireCurrent(NOTICE_READ);
    var files =
        new PrivateFiles(
            store,
            mock(ObjectStorage.class),
            guard,
            mock(AuditTrail.class),
            Clock.systemUTC(),
            mock(TransactionTemplate.class));

    assertThrows(BusinessException.class, () -> files.noticeReferences("file", 1));
    verify(store, never()).noticeReferences("file", 1);
  }

  @Test
  void recordsStorageFailureAndContinuesBatch() {
    var clock = Clock.fixed(Instant.parse("2026-12-09T02:00:00Z"), ZoneOffset.UTC);
    var now = LocalDateTime.now(clock);
    var store = mock(FileStore.class);
    var objects = mock(ObjectStorage.class);
    var blocked = new FileStore.CleanupCandidate("blocked", FileStore.Status.DELETE_PENDING, 0);
    var next = new FileStore.CleanupCandidate("next", FileStore.Status.DELETE_PENDING, 0);
    when(objects.driver()).thenReturn("LOCAL");
    when(store.cleanup(now.minusHours(1), now, "LOCAL")).thenReturn(List.of(blocked, next));
    when(store.claimCleanup(blocked, now, now.plusMinutes(5))).thenReturn(true);
    when(store.claimCleanup(next, now, now.plusMinutes(5))).thenReturn(true);
    doThrow(new IllegalStateException("隔离存储故障")).when(objects).delete("blocked");
    new PrivateFiles(
            store,
            objects,
            mock(ActionGuard.class),
            mock(AuditTrail.class),
            clock,
            mock(TransactionTemplate.class))
        .cleanup();
    verify(store).cleanupFailed(blocked);
    verify(store).cleaned("next", FileStore.Status.DELETE_PENDING);
    verify(store, never()).cleaned("blocked", FileStore.Status.DELETE_PENDING);
  }
}
