package cn.aiplatform.organization.internal.application.command;

import cn.aiplatform.organization.internal.application.model.ImportError;
import cn.aiplatform.organization.internal.application.model.ImportPreview;
import cn.aiplatform.organization.internal.application.model.ImportRow;
import cn.aiplatform.organization.internal.application.port.ImportJobStore;
import cn.aiplatform.organization.internal.application.port.OrganizationStructureLock;
import cn.aiplatform.organization.internal.application.port.OrganizationWorkbook;
import cn.aiplatform.organization.internal.domain.model.Department;
import cn.aiplatform.organization.internal.domain.model.DepartmentFields;
import cn.aiplatform.organization.internal.domain.model.ImportStatus;
import cn.aiplatform.organization.internal.domain.model.Institution;
import cn.aiplatform.organization.internal.domain.model.InstitutionFields;
import cn.aiplatform.organization.internal.domain.model.OrganizationError;
import cn.aiplatform.organization.internal.domain.model.OrganizationKind;
import cn.aiplatform.organization.internal.domain.repository.DepartmentRepository;
import cn.aiplatform.organization.internal.domain.repository.InstitutionRepository;
import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.security.ContentDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/** 导入预检和提交分离，任务归属、有效期、幂等和整体事务均由服务端检查。 */
@Service
public class OrganizationImports {
  /** 基于成熟表格库的解析和输出能力，不承担组织写入。 */
  private final OrganizationWorkbook workbook;

  /** 预检任务快照存储，保留归属、修订和有效期。 */
  private final ImportJobStore jobs;

  /** 只读批量预检与拓扑排序，不写组织数据。 */
  private final ImportValidator validator;

  /** 结构锁及修订号端口，事务内先锁后查。 */
  private final OrganizationStructureLock structureLock;

  /** 机构写用例；事务和不变量由该用例统一维护。 */
  private final InstitutionCommands institutions;

  /** 部门写用例；所属机构不可通过编辑改变。 */
  private final DepartmentCommands departments;

  /** 机构权威存取端口；不暴露HTTP或数据库映射。 */
  private final InstitutionRepository institutionRepository;

  /** 部门权威存取端口；负责独立部门表与版本更新。 */
  private final DepartmentRepository departmentRepository;

  /** 平台统一配置的JSON序列化器，不手工拼接JSON协议。 */
  private final ObjectMapper json;

  /** 注入UTC时钟，方便验证预检过期及时间边界。 */
  private final Clock clock;

  public OrganizationImports(
      OrganizationWorkbook workbook,
      ImportJobStore jobs,
      ImportValidator validator,
      OrganizationStructureLock structureLock,
      InstitutionCommands institutions,
      DepartmentCommands departments,
      InstitutionRepository institutionRepository,
      DepartmentRepository departmentRepository,
      ObjectMapper json,
      Clock clock) {
    this.workbook = workbook;
    this.jobs = jobs;
    this.validator = validator;
    this.structureLock = structureLock;
    this.institutions = institutions;
    this.departments = departments;
    this.institutionRepository = institutionRepository;
    this.departmentRepository = departmentRepository;
    this.json = json;
    this.clock = clock;
  }

  /**
   * 文件解析不持结构锁；预检读取前后修订变化时报告过期，避免混合视图。
   *
   * @return 预检任务、错误和有效期，未写入组织。
   * @param content 受上传和解压边界限制的工作簿内容。
   * @param actor 来自可信认证上下文的操作者标识，不接受请求体伪造。
   */
  public ImportPreview preview(byte[] content, String actor) {
    var rows = workbook.parse(content);
    long revision = structureLock.revision();
    var validation = validator.validate(rows);
    var errors = new ArrayList<>(validation.errors());
    if (revision != structureLock.revision())
      errors.add(new ImportError("ALL", 0, "IMPORT_STALE", "组织已变化，请重新预检"));
    String id = UUID.randomUUID().toString(), token = UUID.randomUUID().toString();
    var job =
        new ImportJobStore.Job(
            id,
            actor,
            errors.isEmpty() ? ImportStatus.READY.name() : ImportStatus.INVALID.name(),
            encode(rows),
            encode(errors),
            revision,
            token,
            clock.instant().plus(Duration.ofMinutes(30)),
            rows.size(),
            ContentDigest.sha256(content));
    jobs.save(job);
    return view(job, rows.size(), errors);
  }

  /**
   * 查询任务只对原创建者开放，避免通过任务标识读取他人上传内容。
   *
   * @return 仅原创建者可见的导入任务结果。
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   * @param actor 来自可信认证上下文的操作者标识，不接受请求体伪造。
   */
  public ImportPreview get(String id, String actor) {
    var job = owned(id, actor);
    return view(job, job.rowCount(), errors(job));
  }

  /**
   * 重复成功提交返回原任务；首次提交在单事务内重新预检并全部写入或回滚。
   *
   * @return 首次或幂等重复确认的任务结果。
   * @param id 稳定业务对象或任务标识，调用方仍须检查存在性和权限。
   * @param token 服务端生成的CSRF或预检确认令牌，不记录明文到日志。
   * @param actor 来自可信认证上下文的操作者标识，不接受请求体伪造。
   */
  @Transactional(rollbackFor = Exception.class)
  public ImportPreview commit(String id, String token, String actor) {
    structureLock.lock();
    var job = owned(id, actor);
    if (!Objects.equals(token, job.previewToken()))
      throw new BusinessException(OrganizationError.IMPORT_INVALID, "确认令牌不匹配");
    if (ImportStatus.COMMITTED.name().equals(job.status()))
      return view(job, job.rowCount(), List.of());
    if (!ImportStatus.READY.name().equals(job.status())
        || !clock.instant().isBefore(job.expiresAt()))
      throw new BusinessException(OrganizationError.IMPORT_EXPIRED, "预检未通过或已过期，请重新上传");
    if (job.revision() != structureLock.revision())
      throw new BusinessException(OrganizationError.IMPORT_STALE, "组织数据已变化，请重新预检");
    var validation = validator.validate(rows(job));
    if (!validation.errors().isEmpty())
      throw new BusinessException(OrganizationError.IMPORT_INVALID, "重新校验失败，未写入数据");
    var orgIds =
        institutionRepository.all().stream()
            .collect(Collectors.toMap(n -> n.fields().code(), Institution::id));
    var deptIds =
        departmentRepository.all().stream()
            .collect(Collectors.toMap(n -> n.fields().code(), Department::id));
    for (var r : validation.ordered()) {
      if (OrganizationKind.INSTITUTION.name().equals(r.kind())) {
        var n =
            institutions.create(
                orgIds.get(r.parentCode()),
                new InstitutionFields(
                    r.code(),
                    r.name(),
                    r.typeCode(),
                    null,
                    null,
                    null,
                    null,
                    r.description(),
                    r.sortOrder()));
        orgIds.put(r.code(), n.id());
      } else {
        var n =
            departments.create(
                orgIds.get(r.institutionCode()),
                deptIds.get(r.parentCode()),
                new DepartmentFields(
                    r.code(), r.name(), r.typeCode(), null, r.description(), r.sortOrder()));
        deptIds.put(r.code(), n.id());
      }
    }
    jobs.committed(id);
    return new ImportPreview(
        id,
        ImportStatus.COMMITTED.name(),
        validation.ordered().size(),
        List.of(),
        token,
        job.expiresAt().toString());
  }

  private ImportJobStore.Job owned(String id, String actor) {
    var j = jobs.find(id);
    if (j == null || !j.actor().equals(actor))
      throw new BusinessException(OrganizationError.ORG_NOT_FOUND, "导入任务不存在");
    return j;
  }

  private ImportPreview view(ImportJobStore.Job j, int count, List<ImportError> errors) {
    return new ImportPreview(
        j.id(), j.status(), count, errors, j.previewToken(), j.expiresAt().toString());
  }

  private List<ImportRow> rows(ImportJobStore.Job j) {
    try {
      return json.readValue(j.payload(), new TypeReference<List<ImportRow>>() {});
    } catch (Exception e) {
      throw new IllegalStateException("导入任务数据损坏", e);
    }
  }

  private List<ImportError> errors(ImportJobStore.Job j) {
    try {
      return json.readValue(j.errors(), new TypeReference<List<ImportError>>() {});
    } catch (Exception e) {
      throw new IllegalStateException("导入错误数据损坏", e);
    }
  }

  private String encode(Object value) {
    try {
      return json.writeValueAsString(value);
    } catch (Exception e) {
      throw new IllegalStateException("导入任务序列化失败", e);
    }
  }
}
