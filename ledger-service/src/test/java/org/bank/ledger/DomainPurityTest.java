package org.bank.ledger;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;


class DomainPurityTest {

    private static final JavaClasses LEDGER_SERVICE_CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("org.bank.ledger");

    @Test
    void domainImportsNothingButJavaAndItself() {
        ArchRule rule = classes()
                .that().resideInAPackage("org.bank.ledger.domain..")
                .should().onlyDependOnClassesThat()
                .resideInAnyPackage("java..", "org.bank.ledger.domain..");

        rule.check(LEDGER_SERVICE_CLASSES);
    }
}
