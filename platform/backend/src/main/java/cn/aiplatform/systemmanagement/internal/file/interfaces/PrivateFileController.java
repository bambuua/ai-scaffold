package cn.aiplatform.systemmanagement.internal.file.interfaces;

import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.FILE_CLEANUP_RETRY;
import static cn.aiplatform.systemmanagement.contract.SystemManagementPermissions.FILE_READ;

import cn.aiplatform.shared.security.ApiAccess;
import cn.aiplatform.systemmanagement.internal.file.application.FileStore;
import cn.aiplatform.systemmanagement.internal.file.application.PrivateFiles;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 管理员查看文件清单，文件内容由所有者或业务权限独立访问。 */
@RestController
public class PrivateFileController {
  /** 清理治理操作输入。 */
  public record Retry(String reason) {}

  /**
   * @param id 文件标识
   * @param input 重新排队原因
   */
  @PostMapping("/api/v1/files/{id}/cleanup-retry")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = FILE_CLEANUP_RETRY, name = "重试失败的文件清理")
  public void retryCleanup(@PathVariable UUID id, @RequestBody Retry input) {
    files.retryCleanup(id.toString(), input.reason());
  }

  /** 文件用例。 */
  private final PrivateFiles files;

  /**
   * @param files 文件用例
   */
  public PrivateFileController(PrivateFiles files) {
    this.files = files;
  }

  /**
   * @param filter 文件筛选
   * @param pageNum 页码
   * @param pageSize 每页行数
   * @return 个人文件分页
   */
  @GetMapping("/api/v1/me/files")
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "查看我的文件")
  public FileStore.Result mine(
      @ModelAttribute FileStore.Filter filter,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize) {
    return files.list(filter, pageNum, pageSize, false);
  }

  /**
   * @param filter 文件筛选
   * @param pageNum 页码
   * @param pageSize 每页行数
   * @return 管理视图文件分页
   */
  @GetMapping("/api/v1/files")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = FILE_READ, name = "查看文件治理清单")
  public FileStore.Result manage(
      @ModelAttribute FileStore.Filter filter,
      @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "20") int pageSize) {
    return files.list(filter, pageNum, pageSize, true);
  }

  /**
   * @param id 文件标识
   * @param pageNum 页码
   * @return 通知引用摘要分页
   */
  @GetMapping("/api/v1/files/{id}/notice-references")
  @ApiAccess(kind = ApiAccess.Kind.PROTECTED, permission = FILE_READ, name = "查看文件的通知引用")
  public FileStore.ReferencePage noticeReferences(
      @PathVariable UUID id, @RequestParam(defaultValue = "1") int pageNum) {
    return files.noticeReferences(id.toString(), pageNum);
  }

  /**
   * @param operation 重试时保持不变的客户端操作标识
   * @param file 待验证文件
   * @return 当前上传记录
   * @throws IOException 请求文件流打开或关闭失败
   */
  @PostMapping("/api/v1/me/files")
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "上传个人文件")
  public FileStore.Entry upload(
      @RequestHeader("Idempotency-Key") UUID operation, @RequestPart("file") MultipartFile file)
      throws IOException {
    try (var input = file.getInputStream()) {
      return files.upload(operation, file.getOriginalFilename(), file.getSize(), input);
    }
  }

  /**
   * @param id 文件标识
   * @return 私有文件流
   */
  @GetMapping("/api/v1/me/files/{id}/content")
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "下载本人文件")
  public ResponseEntity<InputStreamResource> content(@PathVariable String id) {
    return response(files.download(id));
  }

  /**
   * @param download 已完成业务授权的下载
   * @return 禁止浏览器直接执行的附件响应
   */
  public static ResponseEntity<InputStreamResource> response(PrivateFiles.Download download) {
    var entry = download.entry();
    return ResponseEntity.ok()
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(entry.name(), StandardCharsets.UTF_8)
                .build()
                .toString())
        .header("X-Content-Type-Options", "nosniff")
        .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
        .contentType(MediaType.parseMediaType(entry.mediaType()))
        .contentLength(entry.byteSize())
        .body(new InputStreamResource(download.input()));
  }

  /**
   * @param id 待删除的本人文件
   */
  @DeleteMapping("/api/v1/me/files/{id}")
  @ApiAccess(kind = ApiAccess.Kind.SELF, name = "删除本人文件")
  public void delete(@PathVariable String id) {
    files.delete(id);
  }
}
