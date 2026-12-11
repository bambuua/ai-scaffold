package cn.aiplatform.organization;

import static org.assertj.core.api.Assertions.*;

import cn.aiplatform.organization.internal.domain.model.InstitutionFields;
import cn.aiplatform.organization.internal.domain.model.OrganizationStatus;
import cn.aiplatform.organization.internal.domain.service.HierarchyRules;
import cn.aiplatform.shared.error.BusinessException;
import java.util.Map;
import org.junit.jupiter.api.Test;

class OrganizationDomainTest {
  @Test
  void fieldsNormalizeAndValidate() {
    var f = new InstitutionFields(" ab_c ", " 研发 ", null, null, null, null, null, null, 0);
    assertThat(f.code()).isEqualTo("AB_C");
    assertThat(f.name()).isEqualTo("研发");
    assertThatThrownBy(
            () -> new InstitutionFields("bad code", "x", null, null, null, null, null, null, 0))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void ancestorValidationRejectsCyclesAndWrongInstitution() {
    var graph =
        Map.of(
            "a",
            new HierarchyRules.Ancestor("a", null, "org1", OrganizationStatus.ACTIVE),
            "b",
            new HierarchyRules.Ancestor("b", "a", "org1", OrganizationStatus.ACTIVE));
    assertThatThrownBy(() -> HierarchyRules.validate("a", "b", "org1", graph::get))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("上级");
    assertThatThrownBy(() -> HierarchyRules.validate("c", "a", "org2", graph::get))
        .isInstanceOf(BusinessException.class);
    HierarchyRules.validate("c", "a", "org1", graph::get);
  }
}
