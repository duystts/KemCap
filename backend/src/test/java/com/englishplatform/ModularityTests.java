package com.englishplatform;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

/** Ranh giới module (constitution I): vi phạm làm build thất bại. */
class ModularityTests {

  private final ApplicationModules modules =
      ApplicationModules.of(EnglishPlatformApplication.class);

  @Test
  void verifiesModuleBoundaries() {
    modules.verify();
  }

  /**
   * Trong module learning: làm bài ({@code delivery}) không phụ thuộc giao bài ({@code
   * assignment}); delivery chỉ biết interface {@code AssignmentTerms} của chính nó (plan U8, review
   * U8 F6).
   */
  @Test
  void deliveryDoesNotDependOnAssignment() {
    JavaClasses classes =
        new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.englishplatform.learning.internal.test");
    noClasses()
        .that()
        .resideInAPackage("..test.delivery..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("..test.assignment..")
        .check(classes);
  }

  @Test
  void writesModuleDocumentation() {
    new Documenter(modules).writeDocumentation();
  }
}
