package cn.aiplatform.organization.internal.infrastructure.persistence.mapper;

import cn.aiplatform.organization.internal.application.port.ImportJobStore.Job;
import java.time.Instant;
import java.util.Set;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 导入任务采用参数化 SQL，任务完成状态参与导入业务事务。 */
@Mapper
public interface ImportJobMapper {
  /**
   * 持久化预检任务快照，不写入机构和部门业务表。
   *
   * @param job 包含归属、修订号和有效期的导入快照。
   */
  @Insert(
      "INSERT INTO sys_org_import_job(id,actor,status,payload,errors,revision,preview_token,expires_at,row_count,file_sha256) VALUES(#{id},#{actor},#{status},#{payload},#{errors},#{revision},#{previewToken},#{expiresAt},#{rowCount},#{fileSha256})")
  void save(Job job);

  /**
   * 按标识读取权威记录，不存在返回空，由调用用例决定业务错误。
   *
   * @return 权威数据快照，不存在返回空。
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   */
  @Select(
      "SELECT id,actor,status,payload,errors,revision,preview_token,expires_at,row_count,file_sha256 FROM sys_org_import_job WHERE id=#{id}")
  Job find(String id);

  /**
   * 以条件更新将READY任务标记完成，重复提交不得重复写业务。
   *
   * @return 条件更新影响行数，不为1表示状态冲突。
   * @param id 稳定业务对象或任务标识，仍须验证存在性和可见性。
   */
  @Update(
      "UPDATE sys_org_import_job SET status='COMMITTED',committed_at=CURRENT_TIMESTAMP(6),payload='[]',errors='[]' WHERE id=#{id} AND status='READY'")
  int committed(String id);

  /**
   * 批量读取已用编码和墓碑，避免预检逐行查询。
   *
   * @return 包括墓碑的已用编码集合。
   */
  @Select("SELECT CONCAT(kind,':',code) FROM sys_org_code_tombstone")
  Set<String> usedCodes();

  /**
   * 分批移除超期任务；语句参数绑定，保留业务表和永久审计。
   *
   * @param expiredBefore 未提交任务的到期时间边界
   * @param committedBefore 已提交任务的完成时间边界
   * @param batchSize 单次删除上限
   * @return 实际删除数
   */
  @org.apache.ibatis.annotations.Delete(
      "DELETE FROM sys_org_import_job WHERE (status!='COMMITTED' AND expires_at < #{expiredBefore}) OR (status='COMMITTED' AND committed_at < #{committedBefore}) ORDER BY expires_at LIMIT #{batchSize}")
  int purge(Instant expiredBefore, Instant committedBefore, int batchSize);
}
