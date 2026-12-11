package cn.aiplatform.security.internal.auditing.infrastructure;

import cn.aiplatform.security.internal.auditing.application.AuditActorDirectory;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/** 仅读取认证主体对应的登录账号。 */
@Mapper
public interface AuditActorMapper extends AuditActorDirectory {
  @Override
  @Select(
      """
      <script>
      SELECT a.id,CASE WHEN a.subject_kind='BOOTSTRAP' THEN a.subject_id ELSE u.username END AS username
      FROM sys_auth_account a
      LEFT JOIN sys_user u ON a.subject_kind='USER' AND u.id=a.subject_id
      WHERE a.id IN
      <foreach collection="list" item="id" open="(" separator="," close=")">#{id}</foreach>
      </script>
      """)
  List<Account> accounts(List<String> ids);

  @Override
  @Select(
      """
      SELECT a.id FROM sys_auth_account a
      LEFT JOIN sys_user u ON a.subject_kind='USER' AND u.id=a.subject_id
      WHERE (a.subject_kind='BOOTSTRAP' AND a.subject_id=#{username}) OR u.username=#{username}
      """)
  List<String> ids(String username);
}
