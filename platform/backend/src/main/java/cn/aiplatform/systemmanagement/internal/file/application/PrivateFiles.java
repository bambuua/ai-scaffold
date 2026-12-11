package cn.aiplatform.systemmanagement.internal.file.application;

import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.FILE_CLEANUP_RETRY;
import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.FILE_READ;
import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.NOTICE_READ;

import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ActionGuard;
import java.io.InputStream;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** 文件所有权、幂等上传及异步物理删除。 */
@Service
public class PrivateFiles {
  private static final Logger LOG = LoggerFactory.getLogger(PrivateFiles.class);

  /** 单文件最大字节数，与传输上限保持一致。 */
  public static final long MAX_BYTES = 20L * 1024 * 1024;

  /** 文件生命周期元数据。 */
  private final FileStore store;

  /** 当前配置的对象存储。 */
  private final ObjectStorage objects;

  /** 管理可见性验证。 */
  private final ActionGuard actions;

  /** 公共审计。 */
  private final AuditTrail audit;

  /** 服务 UTC 时间。 */
  private final Clock clock;

  /** 仅在内容已写入后开启事务，原子提交元数据和审计。 */
  private final TransactionTemplate transactions;

  /**
   * @param store 文件元数据
   * @param objects 私有对象存储
   * @param actions 统一授权
   * @param audit 公共审计
   * @param clock UTC 时钟
   * @param transactions 文件确认事务
   */
  public PrivateFiles(
      FileStore store,
      ObjectStorage objects,
      ActionGuard actions,
      AuditTrail audit,
      Clock clock,
      TransactionTemplate transactions) {
    this.store = store;
    this.objects = objects;
    this.actions = actions;
    this.audit = audit;
    this.clock = clock;
    this.transactions = transactions;
  }

  /** 层间传递文件名、长度和受保护的读取流。 */
  public record Download(FileStore.Entry entry, InputStream input) {}

  /**
   * @param operation 上传幂等标识
   * @param name 客户端文件名
   * @param bytes 文件字节数
   * @param input 上传流，由接口层关闭
   * @return 文件当前状态
   */
  public FileStore.Entry upload(UUID operation, String name, long bytes, InputStream input) {
    if (bytes > MAX_BYTES) throw new BusinessException(CommonCode.FILE_TOO_LARGE, "单个文件不能超过20 MiB");
    if (bytes < 1
        || name == null
        || !name.contains(".")
        || name.length() > 180
        || name.codePoints()
            .anyMatch(ch -> Character.isISOControl(ch) || Character.getType(ch) == Character.FORMAT)
        || name.contains("/")
        || name.contains("\\")
        || name.contains(":")
        || name.isBlank()) throw new BusinessException(CommonCode.VALIDATION_ERROR, "文件名或文件内容无效");
    String actor = actor();
    String id = UUID.randomUUID().toString();
    String key = operation.toString();
    if (!store.start(id, actor, key, name, bytes, objects.driver()))
      return store.operation(actor, key);
    try {
      var verified = objects.put(id, name, bytes, input);
      transactions.executeWithoutResult(
          transaction -> {
            if (!store.ready(id, verified))
              throw new BusinessException(CommonCode.DATA_CONFLICT, "文件处理状态已变化，请重新上传");
            audit.record(
                AuditEvent.success(
                    "systemmanagement", "UPLOAD_FILE", "FILE", id, Map.of("bytes", bytes)));
          });
    } catch (RuntimeException failure) {
      store.fail(id);
      try {
        objects.delete(id);
      } catch (RuntimeException cleanupFailure) {
        LOG.warn("上传失败后的文件已留待后台清理，文件标识={}", id);
      }
      throw failure;
    }
    return store.owned(id, actor);
  }

  /**
   * @param filter 文件筛选
   * @param number 页码
   * @param size 每页行数
   * @param management 是否为全局管理只读列表
   * @return 筛选后的文件分页
   */
  public FileStore.Result list(FileStore.Filter filter, int number, int size, boolean management) {
    if (management) actions.requireCurrent(FILE_READ);
    if (number < 1
        || size < 1
        || size > 100
        || (filter.keyword() != null && filter.keyword().length() > 180)
        || (filter.mediaType() != null && filter.mediaType().length() > 100)
        || (filter.from() != null
            && filter.until() != null
            && !filter.from().isBefore(filter.until())))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "筛选或分页参数不符合要求");
    var normalized =
        new FileStore.Filter(
            blankToNull(filter.keyword()),
            blankToNull(filter.mediaType()),
            filter.status(),
            filter.from(),
            filter.until());
    return store.page(management ? null : actor(), normalized, number, size);
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  /**
   * @param id 文件标识
   * @return 本人文件内容
   */
  public Download download(String id) {
    return open(owned(id));
  }

  /**
   * 只可在公告可见性通过之后下载其附件。
   *
   * @param notice 已授权的公告
   * @param id 文件标识
   * @return 受保护的流
   */
  public Download noticeContent(String notice, String id) {
    return open(
        store.attachments(notice).stream()
            .filter(file -> file.id().equals(id))
            .findFirst()
            .orElseThrow(PrivateFiles::missing));
  }

  /**
   * @param notice 已授权的通知
   * @param id 已在正文登记的图片
   * @return 可内嵌的静态图片流
   */
  public Download noticeImage(String notice, String id) {
    var image =
        store.attachments(notice).stream()
            .filter(file -> file.id().equals(id))
            .findFirst()
            .orElseThrow(PrivateFiles::missing);
    requireNoticeImage(image);
    return open(image);
  }

  /**
   * @param notice 已完成权限校验的公告
   * @return 公告附件元数据
   */
  public List<FileStore.Entry> noticeAttachments(String notice) {
    return store.attachments(notice);
  }

  /**
   * @param notice 已锁定且已标记删除的通知
   * @return 解除的引用数
   */
  @Transactional(
      propagation = org.springframework.transaction.annotation.Propagation.MANDATORY,
      rollbackFor = Exception.class)
  public int releaseNoticeAttachments(String notice) {
    var attachments = store.attachments(notice);
    // 与绑定操作采用同一顺序，避免和并发文件删除交错。
    attachments.stream().map(FileStore.Entry::id).sorted().forEach(store::lock);
    store.replaceAttachments(notice, List.of());
    return attachments.size();
  }

  /**
   * 仅在草稿写入事务中调用；与文件删除共用文件行锁。
   *
   * @param notice 已锁定的草稿
   * @param ids 选中的下载附件
   * @param images 正文中的私有图片
   */
  @Transactional(rollbackFor = Exception.class)
  public void bindNotice(String notice, List<String> ids, Set<String> images) {
    var wanted = new HashSet<>(ids == null ? List.<String>of() : ids);
    wanted.addAll(images);
    if (wanted.size() > 20 || wanted.contains(null))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "每条通知的图片和附件合计最多 20 个");
    var existing = store.attachments(notice).stream().map(FileStore.Entry::id).toList();
    var ordered = wanted.stream().distinct().sorted().toList();
    String owner = actor();
    for (String id : ordered) {
      var file = store.lock(id);
      if (file == null
          || file.status() != FileStore.Status.READY
          || (!owner.equals(file.ownerId()) && !existing.contains(id))) throw missing();
      if (images.contains(id)) requireNoticeImage(file);
    }
    store.replaceAttachments(notice, ordered);
  }

  private static void requireNoticeImage(FileStore.Entry file) {
    if (!(("image/png".equals(file.mediaType()) || "image/jpeg".equals(file.mediaType()))
        && file.byteSize() <= 5L * 1024 * 1024))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "正文图片须为 5 MiB 以内的 PNG 或 JPEG");
  }

  /**
   * @param id 文件标识
   */
  @Transactional(rollbackFor = Exception.class)
  public void delete(String id) {
    var current = store.lock(id);
    if (current == null || !actor().equals(current.ownerId())) throw missing();
    if (current.status() == FileStore.Status.DELETED
        || current.status() == FileStore.Status.DELETE_PENDING) return;
    if (current.referenceCount() > 0 || !store.markDeletion(id, actor()))
      throw new BusinessException(CommonCode.DATA_CONFLICT, "文件正在处理或已被业务引用，无法删除");
    audit.record(AuditEvent.success("systemmanagement", "DELETE_FILE", "FILE", id, Map.of()));
  }

  /** 转移失败或中断的对象按限量批次幂等清理，失败留在待处理状态重试。 */
  @Scheduled(fixedDelayString = "${platform.files.cleanup-delay-ms:60000}")
  public void cleanup() {
    var now = LocalDateTime.now(clock);
    for (var entry : store.cleanup(now.minusHours(1), now, objects.driver())) {
      try {
        // 先以状态和次数认领，失败对象退出当前可执行队列。
        var next = now.plusMinutes(Math.min(360, 5L << Math.min(entry.attempts(), 7)));
        if (!store.claimCleanup(entry, now, next)) continue;
        if (entry.status() == FileStore.Status.PENDING) {
          store.fail(entry.id());
          continue;
        }
        try {
          objects.delete(entry.id());
        } catch (RuntimeException failure) {
          store.cleanupFailed(entry);
          throw failure;
        }
        store.cleaned(entry.id(), entry.status());
      } catch (RuntimeException failure) {
        LOG.warn("清理文件失败，将重试，文件标识={}", entry.id(), failure);
      }
    }
  }

  /**
   * @param id 已失败的文件清理对象
   * @param reason 管理员重新排队的原因
   */
  @Transactional(rollbackFor = Exception.class)
  public void retryCleanup(String id, String reason) {
    actions.requireCurrent(FILE_CLEANUP_RETRY);
    if (reason == null || reason.isBlank() || reason.strip().length() > 200)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "请输入1—200字重试原因");
    if (store.lock(id) == null) throw missing();
    if (!store.retryCleanup(id, objects.driver()))
      throw new BusinessException(CommonCode.DATA_CONFLICT, "该文件当前无法重新排队，请刷新列表");
    audit.record(
        AuditEvent.success(
            "systemmanagement",
            "RETRY_FILE_CLEANUP",
            "FILE",
            id,
            Map.of("reason", reason.strip())));
  }

  /**
   * @param id 文件标识
   * @param pageNum 页码，从 1 开始
   * @return 当前管理员可读的通知引用摘要
   */
  public FileStore.ReferencePage noticeReferences(String id, int pageNum) {
    actions.requireCurrent(FILE_READ);
    actions.requireCurrent(NOTICE_READ);
    if (pageNum < 1) throw new BusinessException(CommonCode.VALIDATION_ERROR, "页码必须大于零");
    return store.noticeReferences(id, pageNum);
  }

  private Download open(FileStore.Entry entry) {
    if (entry.status() != FileStore.Status.READY) throw missing();
    if (!entry.driver().equals(objects.driver()))
      throw new BusinessException(CommonCode.DEPENDENCY_UNAVAILABLE, "当前文件存储驱动不可用");
    return new Download(entry, objects.open(entry.id()));
  }

  private FileStore.Entry owned(String id) {
    var found = store.owned(id, actor());
    if (found == null) throw missing();
    return found;
  }

  private static BusinessException missing() {
    return new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "文件不存在");
  }

  private static String actor() {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !(authentication.getPrincipal() instanceof cn.aiplatform.shared.security.ActorIdentity))
      throw new BusinessException(CommonCode.UNAUTHENTICATED, "请先登录");
    return authentication.getName();
  }
}
