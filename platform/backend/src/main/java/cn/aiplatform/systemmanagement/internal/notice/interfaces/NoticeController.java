package cn.aiplatform.systemmanagement.internal.notice.interfaces;

import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.NOTICE_READ;
import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.NOTICE_WRITE;

import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.shared.security.ApiAccess;
import cn.aiplatform.systemmanagement.internal.file.interfaces.PrivateFileController;
import cn.aiplatform.systemmanagement.internal.notice.application.NoticeStore;
import cn.aiplatform.systemmanagement.internal.notice.application.Notices;
import java.util.Map;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 管理操作与个人通知使用独立授权。 */
@RestController
public class NoticeController {
  /** 通知生命周期和个人访问用例。 */
  private final Notices notices;

  /**
   * @param notices 通知用例
   */
  public NoticeController(Notices notices) {
    this.notices = notices;
  }

  /**
   * @param status 状态
   * @param pageNum 页码
   * @param pageSize 每页行数
   * @return 管理分页
   */
  @GetMapping("/api/v1/notices")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = NOTICE_READ, name = "查询通知")
  public NoticeStore.Result list(
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize) {
    return notices.list(status, pageNum, pageSize);
  }

  /**
   * @param id 通知标识
   * @return 管理详情
   */
  @GetMapping("/api/v1/notices/{id}")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = NOTICE_READ, name = "读取管理通知详情")
  public Notices.Details details(@PathVariable String id) {
    return notices.details(id);
  }

  /**
   * @param draft 通知草稿
   * @return 新草稿
   */
  @PostMapping("/api/v1/notices")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = NOTICE_WRITE, name = "创建通知草稿")
  public Notices.Details create(@RequestBody Notices.Draft draft) {
    return notices.save(null, 0, draft);
  }

  /**
   * @param id 草稿标识
   * @param tag 原版本
   * @param draft 草稿内容
   * @return 最新草稿
   */
  @PatchMapping("/api/v1/notices/{id}")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = NOTICE_WRITE, name = "编辑通知草稿")
  public Notices.Details edit(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @RequestBody Notices.Draft draft) {
    return notices.save(id, version(tag), draft);
  }

  /**
   * @param id 草稿标识
   * @param tag 原版本
   * @return 已发布通知
   */
  @PostMapping("/api/v1/notices/{id}/publish")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = NOTICE_WRITE, name = "发布通知")
  public NoticeStore.Notice publish(
      @PathVariable String id, @RequestHeader(value = "If-Match", required = false) String tag) {
    return notices.transition(id, version(tag), true, null);
  }

  /**
   * @param id 通知标识
   * @param tag 原版本
   * @param input 撤回原因
   * @return 撤回后的通知
   */
  @PostMapping("/api/v1/notices/{id}/withdraw")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = NOTICE_WRITE, name = "撤回通知")
  public NoticeStore.Notice withdraw(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @RequestBody Withdrawal input) {
    return notices.transition(id, version(tag), false, input.reason());
  }

  /**
   * @param unreadOnly 仅查看未读
   * @param pageNum 页码
   * @param pageSize 每页行数
   * @return 本人通知
   */
  @GetMapping("/api/v1/me/notices")
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "查看个人通知")
  public NoticeStore.Result inbox(
      @RequestParam(defaultValue = "false") boolean unreadOnly,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize) {
    return notices.inbox(unreadOnly, pageNum, pageSize);
  }

  /**
   * @param id 通知标识
   * @return 本人可见详情
   */
  @GetMapping("/api/v1/me/notices/{id}")
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "查看个人通知详情")
  public Notices.Personal visible(@PathVariable String id) {
    return notices.visible(id);
  }

  /**
   * @param id 公告标识
   * @param fileId 附件标识
   * @return 授权后的附件下载流
   */
  @GetMapping("/api/v1/me/notices/{id}/attachments/{fileId}")
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "下载个人通知附件")
  public ResponseEntity<InputStreamResource> attachment(
      @PathVariable String id, @PathVariable String fileId) {
    return PrivateFileController.response(notices.attachment(id, fileId));
  }

  /**
   * @param id 通知标识
   * @param fileId 图片标识
   * @return 个人可见的正文图片
   */
  @GetMapping("/api/v1/me/notices/{id}/images/{fileId}")
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "读取个人通知正文图片")
  public ResponseEntity<InputStreamResource> personalImage(
      @PathVariable String id, @PathVariable String fileId) {
    return imageResponse(notices.image(id, fileId, false));
  }

  /**
   * @param id 通知标识
   * @param fileId 图片标识
   * @return 管理端预览图片
   */
  @GetMapping("/api/v1/notices/{id}/images/{fileId}")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = NOTICE_READ, name = "预览通知正文图片")
  public ResponseEntity<InputStreamResource> managementImage(
      @PathVariable String id, @PathVariable String fileId) {
    return imageResponse(notices.image(id, fileId, true));
  }

  private static ResponseEntity<InputStreamResource> imageResponse(
      cn.aiplatform.systemmanagement.internal.file.application.PrivateFiles.Download image) {
    return ResponseEntity.ok()
        .header("X-Content-Type-Options", "nosniff")
        .header("Cache-Control", "private, no-store")
        .contentType(org.springframework.http.MediaType.parseMediaType(image.entry().mediaType()))
        .contentLength(image.entry().byteSize())
        .body(new InputStreamResource(image.input()));
  }

  /**
   * @return 未读数量
   */
  @GetMapping("/api/v1/me/notices/unread-count")
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "查看个人未读数量")
  public Map<String, Long> unread() {
    return Map.of("count", notices.unread());
  }

  /**
   * @param id 通知标识
   */
  @PutMapping("/api/v1/me/notices/{id}/read")
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "标记个人通知已读")
  public void read(@PathVariable String id) {
    notices.read(id);
  }

  /** 撤回操作要求记录原因。 */
  public record Withdrawal(String reason) {}

  /**
   * @param id 已撤回通知标识
   * @param tag 客户端原版本
   * @param input 删除原因
   */
  @DeleteMapping("/api/v1/notices/{id}")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = NOTICE_WRITE, name = "删除已撤回通知")
  public void delete(
      @PathVariable String id,
      @RequestHeader(value = "If-Match", required = false) String tag,
      @RequestBody Deletion input) {
    notices.delete(id, version(tag), input.reason());
  }

  /** 通知删除原因。 */
  public record Deletion(String reason) {}

  private static long version(String tag) {
    if (tag == null) throw new BusinessException(CommonCode.ETAG_REQUIRED, "请刷新详情后再提交");
    if (!tag.matches("\"[1-9][0-9]{0,17}\""))
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "If-Match版本格式无效");
    return Long.parseLong(tag.substring(1, tag.length() - 1));
  }
}
