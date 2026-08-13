package org.bank.orchestrator;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

class DomainPurityTest {

    private static final JavaClasses ORCHESTRATOR_CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("org.bank.orchestrator");

    @Test
    void givenTheDomainPackage_whenInspectingDependencies_thenOnlyJavaAndDomainTypesAreUsed() {
        ArchRule rule = classes()
                .that().resideInAPackage("org.bank.orchestrator.domain..")
                .should().onlyDependOnClassesThat()
                .resideInAnyPackage("java..", "org.bank.orchestrator.domain..");

        rule.check(ORCHESTRATOR_CLASSES);
    }
}
