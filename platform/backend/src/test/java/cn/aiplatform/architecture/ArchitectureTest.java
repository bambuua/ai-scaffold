package cn.aiplatform.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;

/** 将职责分离规则变成构建门禁，避免目录存在而依赖方向仍然错误。 */
class ArchitectureTest {
  private final com.tngtech.archunit.core.domain.JavaClasses classes =
      new ClassFileImporter()
          .withImportOption(
              com.tngtech.archunit.core.importer.ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
          .importPackages("cn.aiplatform");

  @Test
  void applicationMustNotKnowPersistenceOrHttp() {
    noClasses()
        .that()
        .resideInAPackage("..application..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "..infrastructure..",
            "..interfaces..",
            "org.springframework.jdbc..",
            "com.baomidou..",
            "org.apache.ibatis..")
        .check(classes);
  }

  @Test
  void domainIsFrameworkIndependent() {
    noClasses()
        .that()
        .resideInAPackage("..domain..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "org.springframework..",
            "com.baomidou..",
            "org.apache.ibatis..",
            "..interfaces..",
            "..infrastructure..")
        .check(classes);
  }

  @Test
  void sharedMustNotDependOnBusiness() {
    noClasses()
        .that()
        .resideInAPackage("..shared..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "cn.aiplatform.organization..",
            "cn.aiplatform.security..",
            "cn.aiplatform.user..",
            "cn.aiplatform.authorization..")
        .check(classes);
  }

  @Test
  void businessCannotAccessAuditStorageDirectly() {
    noClasses()
        .that()
        .resideInAnyPackage(
            "cn.aiplatform.organization..",
            "cn.aiplatform.security..",
            "cn.aiplatform.user..",
            "cn.aiplatform.authorization..")
        .should()
        .dependOnClassesThat()
        .haveFullyQualifiedName("cn.aiplatform.shared.audit.AuditMapper")
        .check(classes);
  }

  @Test
  void authorizationUsesForeignPublicContractsOnly() {
    noClasses()
        .that()
        .resideInAPackage("cn.aiplatform.authorization..")
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "cn.aiplatform.security.internal..",
            "cn.aiplatform.user.internal..",
            "cn.aiplatform.organization.internal..")
        .check(classes);
  }

  @Test
  void authenticationUsesPublicAuthorizationContractOnly() {
    noClasses()
        .that()
        .resideInAPackage("cn.aiplatform.security..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("cn.aiplatform.authorization.internal..")
        .check(classes);
  }
}
