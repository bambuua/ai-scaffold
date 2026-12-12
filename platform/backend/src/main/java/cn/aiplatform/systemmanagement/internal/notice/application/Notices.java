package cn.aiplatform.systemmanagement.internal.notice.application;

import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.NOTICE_READ;
import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.NOTICE_WRITE;

import cn.aiplatform.shared.audit.AuditEvent;
import cn.aiplatform.shared.audit.AuditTrail;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ActionGuard;
import cn.aiplatform.shared.security.ActorIdentity;
import cn.aiplatform.systemmanagement.internal.file.application.PrivateFiles;
import cn.aiplatform.systemmanagement.internal.notice.application.NoticeStore.Audience;
import cn.aiplatform.systemmanagement.internal.notice.application.NoticeStore.Notice;
import cn.aiplatform.systemmanagement.internal.notice.application.NoticeStore.Reader;
import cn.aiplatform.systemmanagement.internal.notice.application.NoticeStore.Result;
import cn.aiplatform.systemmanagement.internal.notice.application.NoticeStore.Status;
import cn.aiplatform.user.api.UserIdentity;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 站内公告生命周期与个人收件箱。 */
@Service
public class Notices {
  private static final Set<String> FILTERS = Set.of("DRAFT", "PUBLISHED", "WITHDRAWN", "EXPIRED");
  private static final int MAX_TARGETS = 100;

  /** 通知和受众的原子存储。 */
  private final NoticeStore store;

  /** 用户状态及组织有效性权威。 */
  private final UserIdentity users;

  /** 独立管理动作授权。 */
  private final ActionGuard actions;

  /** 公共审计。 */
  private final AuditTrail audit;

  /** UTC 统一时钟。 */
  private final Clock clock;

  /** 文件引用与私有流访问。 */
  private final PrivateFiles files;

  /**
   * @param store 通知持久化
   * @param users 用户权威接口
   * @param actions 动作权限检查
   * @param audit 公共审计
   * @param clock UTC 时钟
   * @param files 文件引用和下载
   */
  public Notices(
      NoticeStore store,
      UserIdentity users,
      ActionGuard actions,
      AuditTrail audit,
      Clock clock,
      PrivateFiles files) {
    this.store = store;
    this.users = users;
    this.actions = actions;
    this.audit = audit;
    this.clock = clock;
    this.files = files;
  }

  /** 草稿输入，指定受众为稳定用户标识。 */
  public record Draft(
      String title,
      String body,
      Audience audience,
      LocalDateTime expiresAt,
      List<String> users,
      List<String> fileIds,
      /** 省略时按旧纯文本契约保存。 */
      NoticeStore.BodyFormat bodyFormat,
      /** 仅富文本请求填写。 */
      String bodyHtml) {}

  /** 管理详情及受众。 */
  public record Details(Notice notice, List<String> users, List<Attachment> attachments) {}

  /** 个人页面只返回下载所需的文件名和标识。 */
  public record Attachment(String id, String name, long byteSize) {}

  /** 个人详情不暴露指定收件名单。 */
  public record Personal(Notice notice, List<Attachment> attachments) {}

  /**
   * @param state 可选状态
   * @param number 页码
   * @param size 每页数量
   * @return 管理分页
   */
  public Result list(String state, int number, int size) {
    actions.requireCurrent(NOTICE_READ);
    validatePage(number, size);
    if (state != null && state.isBlank()) state = null;
    if (state != null && !FILTERS.contains(state)) invalid("通知状态无效");
    return store.management(state, LocalDateTime.now(clock), number, size);
  }

  /**
   * @param id 通知标识
   * @return 管理详情
   */
  @Transactional(rollbackFor = Exception.class)
  public Details details(String id) {
    actions.requireCurrent(NOTICE_READ);
    var notice = required(store.lock(id));
    return new Details(notice, store.targets(id), attachments(notice));
  }

  /**
   * @param id 非发布中通知标识
   * @param version 客户端原版本
   * @param reason 删除原因
   */
  @Transactional(rollbackFor = Exception.class)
  public void delete(String id, long version, String reason) {
    actions.requireCurrent(NOTICE_WRITE);
    if (reason == null || reason.isBlank() || reason.strip().length() > 200)
      invalid("请填写1—200字删除原因");
    var notice = required(store.lock(id));
    if (notice.version() != version) conflict();
    // 过期是发布时间窗口的派生状态，服务端与条件更新使用同一个时刻。
    var now = LocalDateTime.now(clock);
    if (notice.status() == Status.PUBLISHED
        && (notice.expiresAt() == null || notice.expiresAt().isAfter(now)))
      throw new BusinessException(CommonCode.DATA_CONFLICT, "通知仍在发布中，请先撤回再删除");
    if (!store.deleteInactive(id, version, now)) conflict();
    int released = files.releaseNoticeAttachments(id);
    audit.record(
        AuditEvent.success(
            "systemmanagement",
            "DELETE_NOTICE",
            "NOTICE",
            id,
            Map.of("reason", reason.strip(), "releasedAttachments", released)));
  }

  /**
   * @param id 草稿标识，新增时为空
   * @param version 原版本，新增时为零
   * @param draft 待校验的草稿
   * @return 保存后的草稿详情
   */
  @Transactional(rollbackFor = Exception.class)
  public Details save(String id, long version, Draft draft) {
    actions.requireCurrent(NOTICE_WRITE);
    if (draft.title() == null
        || draft.title().isBlank()
        || draft.title().strip().length() > 120
        || draft.audience() == null) invalid("请填写标题、正文和收件范围");
    var body = NoticeBody.validate(draft.bodyFormat(), draft.body(), draft.bodyHtml());
    var attachmentIds =
        draft.fileIds() == null ? List.<String>of() : draft.fileIds().stream().distinct().toList();
    if (attachmentIds.size() > 20
        || attachmentIds.stream()
            .anyMatch(
                fileId ->
                    fileId == null
                        || !fileId.matches("(?i)[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}")))
      invalid("附件标识无效或超过 20 个");
    var inlineImageIds = NoticeBody.imageIds(body.html());
    long overlap = attachmentIds.stream().filter(inlineImageIds::contains).count();
    if (attachmentIds.size() + body.imageCount() - overlap > 20) invalid("每条通知的图片和附件合计最多 20 个");
    List<String> targets = validatedTargets(draft);
    String key = id == null ? UUID.randomUUID().toString() : id;
    if (id != null) ensureVersionAndStatus(required(store.lock(id)), version, Status.DRAFT);
    var notice =
        new Notice(
            key,
            draft.title().strip(),
            body.text(),
            draft.audience(),
            Status.DRAFT,
            draft.expiresAt(),
            null,
            version,
            body.format(),
            body.html(),
            String.join(",", attachmentIds));
    if (id == null) {
      store.insert(
          new Notice(
              key,
              notice.title(),
              notice.body(),
              notice.audience(),
              notice.status(),
              notice.expiresAt(),
              null,
              1,
              notice.bodyFormat(),
              notice.bodyHtml(),
              notice.attachmentIds()));
    } else if (!store.edit(notice)) {
      conflict();
    }
    store.replaceTargets(key, targets);
    files.bindNotice(key, attachmentIds, inlineImageIds);
    audit.record(AuditEvent.success("systemmanagement", "SAVE_NOTICE", "NOTICE", key, Map.of()));
    var saved = required(store.lock(key));
    return new Details(saved, targets, attachments(saved));
  }

  /**
   * @param id 通知标识
   * @param version 原版本
   * @param publish 是否由草稿转为发布
   * @param reason 撤回原因，发布时可空
   * @return 最新通知
   */
  @Transactional(rollbackFor = Exception.class)
  public Notice transition(String id, long version, boolean publish, String reason) {
    actions.requireCurrent(NOTICE_WRITE);
    var now = LocalDateTime.now(clock);
    var notice = required(store.lock(id));
    if (publish && notice.status() == Status.PUBLISHED && version == notice.version() - 1)
      return notice;
    ensureVersionAndStatus(notice, version, publish ? Status.DRAFT : Status.PUBLISHED);
    if (publish) {
      if (notice.expiresAt() != null && !notice.expiresAt().isAfter(now)) invalid("截止时间必须晚于发布时间");
      for (String userId : store.targets(id)) {
        var user = users.byId(userId);
        if (user == null || !user.active() || !user.organizationValid()) invalid("收件人不再有效，请更新草稿");
      }
    } else if (reason == null || reason.isBlank() || reason.strip().length() > 200) {
      invalid("请填写不超过200字的撤回原因");
    }
    var next = publish ? Status.PUBLISHED : Status.WITHDRAWN;
    if (!store.transition(notice, next, now, reader().actor())) conflict();
    audit.record(
        AuditEvent.success(
            "systemmanagement",
            publish ? "PUBLISH_NOTICE" : "WITHDRAW_NOTICE",
            "NOTICE",
            id,
            publish ? Map.of() : Map.of("reason", reason.strip())));
    return required(store.lock(id));
  }

  /**
   * @param unreadOnly 是否仅查询未读
   * @param number 页码
   * @param size 每页数量
   * @return 本人可见通知
   */
  public Result inbox(boolean unreadOnly, int number, int size) {
    validatePage(number, size);
    return store.inbox(reader(), unreadOnly, number, size);
  }

  /**
   * @param id 通知标识
   * @return 本人可读的通知
   */
  public Personal visible(String id) {
    var notice = required(store.visible(id, reader()));
    return new Personal(notice, attachments(notice));
  }

  /**
   * @param id 公告标识
   * @param fileId 附件标识
   * @return 当前公告下授权的文件内容
   */
  public PrivateFiles.Download attachment(String id, String fileId) {
    required(store.visible(id, reader()));
    return files.noticeContent(id, fileId);
  }

  /**
   * @param id 通知标识
   * @param fileId 图片标识
   * @param manage 管理预览，个人阅读须校验发布与受众
   * @return 已授权的正文图片流
   */
  @Transactional(rollbackFor = Exception.class)
  public PrivateFiles.Download image(String id, String fileId, boolean manage) {
    if (manage) actions.requireCurrent(NOTICE_READ);
    var notice = required(manage ? store.lock(id) : store.visible(id, reader()));
    if (!NoticeBody.imageIds(notice.bodyHtml()).contains(fileId))
      throw new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "正文图片不存在");
    return files.noticeImage(id, fileId);
  }

  private List<Attachment> attachments(Notice notice) {
    var ids = notice.attachmentIds() == null ? null : Set.of(notice.attachmentIds().split(","));
    return files.noticeAttachments(notice.id()).stream()
        .filter(file -> ids == null || ids.contains(file.id()))
        .map(file -> new Attachment(file.id(), file.name(), file.byteSize()))
        .toList();
  }

  /**
   * @return 本人未读数量
   */
  public long unread() {
    return store.unread(reader());
  }

  /**
   * @param id 待标记的本人通知
   */
  @Transactional(rollbackFor = Exception.class)
  public void read(String id) {
    var actor = reader();
    required(store.visible(id, actor));
    store.read(id, actor);
  }

  private List<String> validatedTargets(Draft draft) {
    if (draft.audience() == Audience.ALL) return List.of();
    if (draft.users() == null || draft.users().isEmpty() || draft.users().size() > MAX_TARGETS)
      invalid("指定受众必须选择1—100个账号");
    for (String id : draft.users()) {
      if (id == null || !id.matches("(?i)[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"))
        invalid("收件用户标识不正确");
    }
    return draft.users().stream().distinct().toList();
  }

  private Reader reader() {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !(authentication.getPrincipal() instanceof ActorIdentity identity))
      throw new BusinessException(CommonCode.UNAUTHENTICATED, "请先登录");
    return new Reader(
        authentication.getName(), identity.actorSubject().userId(), LocalDateTime.now(clock));
  }

  private static void validatePage(int number, int size) {
    if (number < 1 || size < 1 || size > 100) invalid("筛选或分页参数不符合要求");
  }

  private static Notice required(Notice notice) {
    if (notice == null) throw new BusinessException(CommonCode.RESOURCE_NOT_FOUND, "通知不存在");
    return notice;
  }

  private static void ensureVersionAndStatus(Notice notice, long version, Status status) {
    if (notice.version() != version) conflict();
    if (notice.status() != status)
      throw new BusinessException(CommonCode.DATA_CONFLICT, "当前通知状态不能执行此操作");
  }

  private static void conflict() {
    throw new BusinessException(CommonCode.ETAG_MISMATCH, "通知已更新，请重新读取");
  }

  private static void invalid(String message) {
    throw new BusinessException(CommonCode.VALIDATION_ERROR, message);
  }
}
