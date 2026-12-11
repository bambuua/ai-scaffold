package cn.aiplatform.systemmanagement.internal.notice.infrastructure;

import cn.aiplatform.systemmanagement.internal.notice.application.NoticeStore;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Repository;

/** 通知 MyBatis-Plus 适配，负责把数据库分页转换为业务结果。 */
@Repository
public class MybatisNoticeStore implements NoticeStore {
  /** 通知数据映射。 */
  private final NoticeMapper mapper;

  /**
   * @param mapper 通知数据映射
   */
  public MybatisNoticeStore(NoticeMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public void insert(Notice notice) {
    mapper.insert(notice);
  }

  @Override
  public Notice lock(String id) {
    return mapper.lock(id);
  }

  @Override
  public boolean deleteWithdrawn(String id, long version, LocalDateTime now) {
    return mapper.deleteWithdrawn(id, version, now) == 1;
  }

  @Override
  public boolean edit(Notice notice) {
    return mapper.edit(notice) == 1;
  }

  @Override
  public boolean transition(Notice notice, Status status, LocalDateTime time, String actor) {
    return mapper.transition(notice, status, time, actor) == 1;
  }

  @Override
  public void replaceTargets(String id, List<String> users) {
    mapper.clearTargets(id);
    if (!users.isEmpty()) mapper.insertTargets(id, users);
  }

  @Override
  public List<String> targets(String id) {
    return mapper.targets(id);
  }

  @Override
  public Result management(String state, LocalDateTime now, int number, int size) {
    var page = mapper.management(new Page<>(number, size), state, now);
    return new Result(page.getRecords(), page.getTotal(), number, size);
  }

  @Override
  public Result inbox(Reader reader, boolean unreadOnly, int number, int size) {
    var page = mapper.inbox(new Page<>(number, size), reader, unreadOnly);
    return new Result(page.getRecords(), page.getTotal(), number, size);
  }

  @Override
  public Notice visible(String id, Reader reader) {
    return mapper.visible(id, reader);
  }

  @Override
  public long unread(Reader reader) {
    return mapper.unread(reader);
  }

  @Override
  public void read(String id, Reader reader) {
    mapper.read(id, reader);
  }
}
