package cn.aiplatform.organization.internal.infrastructure.persistence.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 当前页统计一次聚合读取，避免每个节点单独统计。 */
@Mapper
public interface OrganizationCountMapper {
  record Count(String id, long total) {}

  /**
   * 批量聚合当前页机构直属下级数，ids不得为空。
   *
   * @return 按机构标识分组的直属下级数量。
   * @param ids 非空且有界的对象标识集合。
   */
  @Select(
      "<script>SELECT parent_id AS id,COUNT(*) AS total FROM sys_institution WHERE parent_id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach> GROUP BY parent_id</script>")
  List<Count> institutionChildren(@Param("ids") List<String> ids);

  /**
   * 批量聚合当前页部门直属下级数，避免逐节点查询。
   *
   * @return 按部门标识分组的直属下级数量。
   * @param ids 非空且有界的对象标识集合。
   */
  @Select(
      "<script>SELECT parent_id AS id,COUNT(*) AS total FROM sys_department WHERE parent_id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach> GROUP BY parent_id</script>")
  List<Count> departmentChildren(@Param("ids") List<String> ids);

  /**
   * 批量统计机构所属部门，不包含子机构的部门。
   *
   * @return 按机构标识分组的直属部门数量。
   * @param ids 非空且有界的对象标识集合。
   */
  @Select(
      "<script>SELECT institution_id AS id,COUNT(*) AS total FROM sys_department WHERE institution_id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach> GROUP BY institution_id</script>")
  List<Count> institutionDepartments(@Param("ids") List<String> ids);
}
