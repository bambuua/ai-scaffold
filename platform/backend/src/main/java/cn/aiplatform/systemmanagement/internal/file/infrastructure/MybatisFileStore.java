package cn.aiplatform.systemmanagement.internal.file.infrastructure;

import cn.aiplatform.systemmanagement.internal.file.application.FileStore;
import cn.aiplatform.systemmanagement.internal.file.application.ObjectStorage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

/** 文件元数据 MyBatis-Plus 实现。 */
@Repository
public class MybatisFileStore implements FileStore {
  /** 元数据映射。 */
  private final FileMapper mapper;

  /**
   * @param mapper 元数据映射
   */
  public MybatisFileStore(FileMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public boolean start(
      String id, String actor, String operation, String name, long bytes, String driver) {
    try {
      return mapper.start(id, actor, operation, name, bytes, driver) == 1;
    } catch (DuplicateKeyException duplicate) {
      return false;
    }
  }

  @Override
  public Entry operation(String actor, String operation) {
    return mapper.operation(actor, operation);
  }

  @Override
  public Entry owned(String id, String actor) {
    return mapper.owned(id, actor);
  }

  @Override
  public Entry lock(String id) {
    return mapper.lock(id);
  }

  @Override
  public List<Entry> attachments(String resource) {
    return mapper.attachments(resource);
  }

  @Override
  public void replaceAttachments(String resource, List<String> ids) {
    mapper.clearAttachments(resource);
    if (!ids.isEmpty()) mapper.insertAttachments(resource, ids);
  }

  @Override
  public boolean ready(String id, ObjectStorage.Verified result) {
    return mapper.ready(id, result) == 1;
  }

  @Override
  public void fail(String id) {
    mapper.fail(id);
  }

  @Override
  public boolean markDeletion(String id, String actor) {
    return mapper.markDeletion(id, actor) == 1;
  }

  @Override
  public List<CleanupCandidate> cleanup(LocalDateTime cutoff, LocalDateTime now, String driver) {
    return mapper.cleanup(cutoff, now, driver);
  }

  @Override
  public boolean claimCleanup(CleanupCandidate candidate, LocalDateTime now, LocalDateTime next) {
    return mapper.claimCleanup(candidate, now, next) == 1;
  }

  @Override
  public void cleanupFailed(CleanupCandidate candidate) {
    mapper.cleanupFailed(candidate);
  }

  @Override
  public boolean retryCleanup(String id, String driver) {
    return mapper.retryCleanup(id, driver) == 1;
  }

  @Override
  public void cleaned(String id, Status status) {
    mapper.cleaned(id, status);
  }

  @Override
  public Result page(String actor, Filter filter, int number, int size) {
    var result = mapper.page(new Page<>(number, size), actor, filter);
    return new Result(result.getRecords(), result.getTotal(), number, size);
  }

  @Override
  public ReferencePage noticeReferences(String id, int pageNum) {
    var page = mapper.noticeReferences(new Page<>(pageNum, 20), id);
    return new ReferencePage(page.getRecords(), page.getTotal());
  }
}
