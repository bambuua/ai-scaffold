package cn.aiplatform.organization.internal.infrastructure.persistence.repository;

import cn.aiplatform.organization.internal.domain.model.Department;
import cn.aiplatform.organization.internal.domain.model.DepartmentFields;
import cn.aiplatform.organization.internal.domain.model.Institution;
import cn.aiplatform.organization.internal.domain.model.InstitutionFields;
import cn.aiplatform.organization.internal.domain.model.OrganizationLimits;
import cn.aiplatform.organization.internal.infrastructure.persistence.entity.DepartmentEntity;
import cn.aiplatform.organization.internal.infrastructure.persistence.entity.InstitutionEntity;
import java.time.ZoneOffset;
import java.util.Locale;

/** 独立对象的显式映射，重复少量赋值避免万能业务父类和反射复制。 */
final class EntityMapping {
  private EntityMapping() {}

  static Institution from(InstitutionEntity e) {
    return e == null
        ? null
        : new Institution(
            e.getId(),
            e.getParentId(),
            new InstitutionFields(
                e.getCode(),
                e.getName(),
                e.getTypeCode(),
                e.getShortName(),
                e.getManagerUserId(),
                e.getContactName(),
                e.getContactPhone(),
                e.getDescription(),
                e.getSortOrder()),
            e.getStatus(),
            e.getVersion(),
            e.getCreatedAt() == null ? null : e.getCreatedAt().toInstant(ZoneOffset.UTC).toString(),
            e.getUpdatedAt() == null
                ? null
                : e.getUpdatedAt().toInstant(ZoneOffset.UTC).toString());
  }

  static InstitutionEntity to(Institution value) {
    var e = new InstitutionEntity();
    var f = value.fields();
    e.setId(value.id());
    e.setVersion(value.version());
    e.setCode(f.code());
    e.setName(f.name());
    e.setNameKey(f.name().toLowerCase(Locale.ROOT));
    e.setParentId(value.parentId());
    e.setParentKey(value.parentId() == null ? OrganizationLimits.ROOT_KEY : value.parentId());
    e.setTypeCode(f.typeCode());
    e.setManagerUserId(f.managerUserId());
    e.setDescription(f.description());
    e.setSortOrder(f.sortOrder());
    e.setStatus(value.status());
    e.setShortName(f.shortName());
    e.setContactName(f.contactName());
    e.setContactPhone(f.contactPhone());
    return e;
  }

  static Department from(DepartmentEntity e) {
    return e == null
        ? null
        : new Department(
            e.getId(),
            e.getInstitutionId(),
            e.getParentId(),
            new DepartmentFields(
                e.getCode(),
                e.getName(),
                e.getTypeCode(),
                e.getManagerUserId(),
                e.getDescription(),
                e.getSortOrder()),
            e.getStatus(),
            e.getVersion(),
            e.getCreatedAt() == null ? null : e.getCreatedAt().toInstant(ZoneOffset.UTC).toString(),
            e.getUpdatedAt() == null
                ? null
                : e.getUpdatedAt().toInstant(ZoneOffset.UTC).toString());
  }

  static DepartmentEntity to(Department value) {
    var e = new DepartmentEntity();
    var f = value.fields();
    e.setId(value.id());
    e.setVersion(value.version());
    e.setCode(f.code());
    e.setName(f.name());
    e.setNameKey(f.name().toLowerCase(Locale.ROOT));
    e.setParentId(value.parentId());
    e.setParentKey(value.parentId() == null ? OrganizationLimits.ROOT_KEY : value.parentId());
    e.setTypeCode(f.typeCode());
    e.setManagerUserId(f.managerUserId());
    e.setDescription(f.description());
    e.setSortOrder(f.sortOrder());
    e.setStatus(value.status());
    e.setInstitutionId(value.institutionId());
    return e;
  }
}
